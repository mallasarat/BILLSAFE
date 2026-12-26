package `in`.billsafe.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import `in`.billsafe.app.BillSafeApp
import `in`.billsafe.app.MainActivity
import `in`.billsafe.app.R
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.LifecycleKind
import `in`.billsafe.app.core.LifecycleRecord
import `in`.billsafe.app.core.LifespanEngine
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Pure JVM deadline selection, snooze filtering, urgency sorting, and same-day grouping.
 * Kept Android-free so JUnit tests verify exact Deadline Guard behavior.
 */
object DeadlineGuardLogic {
    fun kindLabel(kind: LifecycleKind): String = when (kind) {
        LifecycleKind.RETURN_WINDOW -> "Return"
        LifecycleKind.WARRANTY -> "Warranty"
        LifecycleKind.COMPLAINT_REPLY -> "Reply"
        LifecycleKind.EXTENDED_WARRANTY_CUTOFF -> "Cutoff"
        LifecycleKind.INSURANCE -> "Insurance"
        LifecycleKind.CONSUMABLE -> "Consumable"
        LifecycleKind.MAINTENANCE -> "Care"
    }

    /** Urgency sort: overdue first (most overdue at top), due today, then soonest upcoming date. */
    fun sortComingUp(items: List<LifecycleRecord>, todayIso: String): List<LifecycleRecord> =
        items.filter { it.doneAtIso == null }
            .sortedWith(
                compareBy<LifecycleRecord> { DateUtilsIst.diffDays(todayIso, it.dueDate) }
                    .thenBy { kindPriority(it.kind) }
                    .thenBy { it.title }
            )

    private fun kindPriority(kind: LifecycleKind): Int = when (kind) {
        LifecycleKind.RETURN_WINDOW -> 0
        LifecycleKind.COMPLAINT_REPLY -> 1
        LifecycleKind.WARRANTY -> 2
        LifecycleKind.EXTENDED_WARRANTY_CUTOFF -> 3
        else -> 4
    }

    /**
     * Selects deadlines due for notification today:
     * - Skips completed items (`doneAtIso != null`)
     * - Skips already-notified today (`lastNotifiedDate == todayIso`)
     * - Skips snoozed items (`snoozedUntilDate > todayIso`)
     * - Fires overdue items (up to 7d past, plus any return/reply overdue), due today, or matching `remindDays`
     */
    fun selectDueForNotification(
        items: List<LifecycleRecord>,
        todayIso: String
    ): List<Pair<LifecycleRecord, Long>> =
        items.filter { lc ->
            lc.doneAtIso == null &&
                lc.lastNotifiedDate != todayIso &&
                (lc.snoozedUntilDate.isNullOrBlank() || lc.snoozedUntilDate <= todayIso)
        }
            .map { lc -> lc to DateUtilsIst.diffDays(todayIso, lc.dueDate) }
            .filter { (lc, days) ->
                when {
                    days < 0L -> days >= -7L ||
                        lc.kind == LifecycleKind.RETURN_WINDOW ||
                        lc.kind == LifecycleKind.COMPLAINT_REPLY
                    days == 0L -> true
                    days <= 60L -> days.toInt() in lc.remindDays
                    else -> false
                }
            }
            .sortedBy { it.second }

    /** Groups due notifications by their due date so several on the same day trigger one grouped summary. */
    fun groupByDueDate(
        due: List<Pair<LifecycleRecord, Long>>
    ): Map<String, List<Pair<LifecycleRecord, Long>>> = due.groupBy { it.first.dueDate }
}

class DeadlineReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = (applicationContext as BillSafeApp).repository
        val state = repo.getCurrentState()
        if (!state.profile.localPushReminders) return Result.success()
        if (!areNotificationsEnabled(applicationContext)) return Result.success()

        ensureChannel(applicationContext)
        // Use device local timezone so travelling / timezone changes fire accurately on the user's day.
        val today = LocalDate.now(ZoneId.systemDefault()).toString()
        val pi = openAppIntent(applicationContext)
        val manager = NotificationManagerCompat.from(applicationContext)

        val dueNow = DeadlineGuardLogic.selectDueForNotification(state.lifecycles, today)
        val grouped = DeadlineGuardLogic.groupByDueDate(dueNow)

        val notifiedLifecycleIds = mutableListOf<String>()
        grouped.forEach { (dueDate, itemsForDay) ->
            val groupKey = "$GROUP_PREFIX$dueDate"
            itemsForDay.forEach { (lc, daysLeft) ->
                val (title, body) = formatAlertCopy(lc, daysLeft)
                notifyDeadline(manager, lc, title, body, pi, groupKey)
                notifiedLifecycleIds += lc.id
            }

            // When 2+ deadlines fall on the same day, post one clean grouped summary notification.
            if (itemsForDay.size >= 2) {
                val inbox = NotificationCompat.InboxStyle()
                    .setBigContentTitle("${itemsForDay.size} deadlines on ${DateUtilsIst.formatDisplayDate(dueDate)}")
                itemsForDay.take(5).forEach { (lc, _) ->
                    inbox.addLine("${DeadlineGuardLogic.kindLabel(lc.kind)}: ${lc.title}")
                }
                val summary = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle("${itemsForDay.size} deadlines due")
                    .setContentText(itemsForDay.joinToString(", ") { it.first.title }.take(120))
                    .setStyle(inbox)
                    .setGroup(groupKey)
                    .setGroupSummary(true)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build()
                safeNotify(manager, ("group-$dueDate").hashCode(), summary)
            }
        }
        if (notifiedLifecycleIds.isNotEmpty()) {
            repo.markLifecyclesNotified(notifiedLifecycleIds, today)
        }

        // Asset lifespan milestones (75%, 85%, 95%)
        val milestones = listOf(75, 85, 95)
        state.assets
            .filter { !it.purchaseDate.isNullOrBlank() && it.expectedLifespanMonths > 0 }
            .forEach { asset ->
                val health = LifespanEngine.calculateAssetHealth(
                    amountPaise = asset.amountPaise,
                    purchaseDate = asset.purchaseDate,
                    expectedLifespanMonths = asset.expectedLifespanMonths,
                    todayIso = today
                )
                val hit = milestones.lastOrNull { health.lifespanUsedPercent >= it } ?: 0
                if (hit > asset.lastLifecycleAlertPercent) {
                    val title = if (hit >= 95) "${asset.name} nearly complete" else "${asset.name} at ${hit}% life"
                    val body = when {
                        hit >= 95 -> "Estimated life is almost used up (~${health.remainingMonths} mo left). Plan replacement or inspect it."
                        else -> "Nearing completion (~${health.remainingMonths} mo left). Schedule a manual checkup to stretch its life."
                    }
                    notifySimple(manager, ("asset-life-" + asset.id).hashCode(), title, body, pi)
                    repo.markAssetLifecycleAlert(asset.id, hit)
                }
            }

        // Analyzed product alerts & consolidated daily care nudge
        var pendingDailyTasks = 0
        val nudgeProductIds = mutableListOf<String>()
        state.analyzedProducts.forEach { prod ->
            val hit = milestones.lastOrNull { prod.lifeUsedPercent >= it } ?: 0
            if (hit > prod.lastLifecycleAlertPercent) {
                val title = if (hit >= 95) "${prod.productName} almost complete" else "${prod.productName} at ${hit}% life"
                val body = "~${prod.estimatedRemainingDays} days left based on your usage. Check it now or refresh your Analyzer plan."
                notifySimple(manager, ("anl-life-" + prod.id).hashCode(), title, body, pi)
                repo.markAnalyzedProductAlert(prod.id, hit)
            }
            val dueTodayCount = prod.dailyPlan.count {
                it.frequency.equals("Daily", ignoreCase = true) && today !in it.completedDates
            }
            if (dueTodayCount > 0 && prod.lastDailyNudgeDate != today) {
                pendingDailyTasks += dueTodayCount
                nudgeProductIds += prod.id
            }
        }
        if (pendingDailyTasks > 0) {
            val summary = if (nudgeProductIds.size == 1) {
                val only = state.analyzedProducts.first { it.id == nudgeProductIds.first() }
                "$pendingDailyTasks quick care step(s) for ${only.productName} today."
            } else {
                "$pendingDailyTasks quick care steps across ${nudgeProductIds.size} daily products."
            }
            notifySimple(manager, DAILY_NUDGE_ID, "Daily care plan ready", summary, pi)
            nudgeProductIds.forEach { pid ->
                repo.markAnalyzedProductAlert(pid, milestonePercent = 0, dailyNudgeDate = today)
            }
        }

        return Result.success()
    }

    private fun formatAlertCopy(lc: LifecycleRecord, daysLeft: Long): Pair<String, String> =
        when (lc.kind) {
            LifecycleKind.RETURN_WINDOW -> when {
                daysLeft < 0L -> "Return window passed ${-daysLeft}d ago" to lc.title
                daysLeft == 0L -> "Last day to return" to "${lc.title} — request return before midnight if needed."
                daysLeft == 1L -> "Return window closes tomorrow" to lc.title
                else -> "Return closes in ${daysLeft}d" to lc.title
            }
            LifecycleKind.COMPLAINT_REPLY -> when {
                daysLeft < 0L -> "Complaint reply overdue (${-daysLeft}d)" to "${lc.title} — follow up or escalate with your ticket #."
                daysLeft == 0L -> "Promised reply due today" to lc.title
                daysLeft == 1L -> "Complaint reply due tomorrow" to lc.title
                else -> "Complaint reply due in ${daysLeft}d" to lc.title
            }
            LifecycleKind.WARRANTY -> when {
                daysLeft < 0L -> "Warranty ended ${-daysLeft}d ago" to "${lc.title} — save bill for paid service quotes."
                daysLeft == 0L -> "Warranty ends today" to "${lc.title} — report any defect to the shopkeeper or brand now."
                daysLeft == 1L -> "Warranty fades tomorrow" to "${lc.title} — do a quick checkup before cover ends."
                daysLeft <= 14L -> "Warranty fading in ${daysLeft}d" to "${lc.title} — book a checkup or extend warranty now."
                else -> "Warranty ending in ${daysLeft}d" to "${lc.title} — consider an extended warranty or checkup."
            }
            LifecycleKind.EXTENDED_WARRANTY_CUTOFF -> when {
                daysLeft <= 0L -> "Last day to extend warranty" to lc.title
                else -> "Extend warranty cutoff (${daysLeft}d)" to "${lc.title} — after this date, extension closes."
            }
            else -> when {
                daysLeft < 0L -> "BillSafe · ${-daysLeft}d overdue" to lc.title
                daysLeft == 0L -> "BillSafe · Due today" to lc.title
                daysLeft == 1L -> "BillSafe · Due tomorrow" to lc.title
                else -> "BillSafe · Due in ${daysLeft}d" to lc.title
            }
        }

    private fun actionPendingIntent(
        action: String,
        lifecycleId: String,
        notifId: Int,
        requestOffset: Int
    ): PendingIntent {
        val intent = Intent(applicationContext, DeadlineActionReceiver::class.java).apply {
            this.action = action
            putExtra(DeadlineActionReceiver.EXTRA_LIFECYCLE_ID, lifecycleId)
            putExtra(DeadlineActionReceiver.EXTRA_NOTIF_ID, notifId)
        }
        return PendingIntent.getBroadcast(
            applicationContext,
            notifId + requestOffset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifyDeadline(
        manager: NotificationManagerCompat,
        lc: LifecycleRecord,
        title: String,
        body: String,
        pi: PendingIntent,
        groupKey: String
    ) {
        val notifId = lc.id.hashCode()
        val donePi = actionPendingIntent(DeadlineActionReceiver.ACTION_DONE, lc.id, notifId, 11)
        val snoozePi = actionPendingIntent(DeadlineActionReceiver.ACTION_SNOOZE, lc.id, notifId, 23)
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pi)
            .setGroup(groupKey)
            .setAutoCancel(true)
            .addAction(0, "Done", donePi)
            .addAction(0, "Snooze 1d", snoozePi)
            .build()
        safeNotify(manager, notifId, notif)
    }

    private fun notifySimple(
        manager: NotificationManagerCompat,
        id: Int,
        title: String,
        body: String,
        pi: PendingIntent
    ) {
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        safeNotify(manager, id, notif)
    }

    private fun safeNotify(manager: NotificationManagerCompat, id: Int, notif: android.app.Notification) {
        if (!areNotificationsEnabled(applicationContext)) return
        try {
            manager.notify(id, notif)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }

    companion object {
        const val CHANNEL_ID = "billsafe_deadlines"
        private const val WORK_NAME = "billsafe_daily_deadlines"
        private const val GROUP_PREFIX = "billsafe_due_"
        private const val DAILY_NUDGE_ID = 9001

        fun hasNotificationPermission(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

        fun areNotificationsEnabled(context: Context): Boolean =
            hasNotificationPermission(context) &&
                NotificationManagerCompat.from(context).areNotificationsEnabled()

        private fun openAppIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                100,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun ensureChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_deadlines),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_deadlines_desc)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }

        fun sendTestAlert(context: Context): Boolean {
            if (!areNotificationsEnabled(context)) return false
            ensureChannel(context)
            val body = "BillSafe alerts are live: return windows, warranty ends, complaint replies, and snooze/done actions."
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Deadline Guard active")
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openAppIntent(context))
                .setAutoCancel(true)
                .build()
            return try {
                NotificationManagerCompat.from(context).notify(9900, notif)
                true
            } catch (_: SecurityException) {
                false
            }
        }

        fun schedule(context: Context) {
            val work = PeriodicWorkRequestBuilder<DeadlineReminderWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                work
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
