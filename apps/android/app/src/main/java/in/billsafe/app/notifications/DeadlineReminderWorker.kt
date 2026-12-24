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
import `in`.billsafe.app.core.LifespanEngine
import `in`.billsafe.app.core.LifecycleKind
import java.util.concurrent.TimeUnit

class DeadlineReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = (applicationContext as BillSafeApp).repository
        val state = repo.getCurrentState()
        if (!state.profile.localPushReminders) return Result.success()
        if (!hasNotificationPermission(applicationContext)) return Result.success()

        ensureChannel(applicationContext)
        val today = DateUtilsIst.todayIso()
        val pi = openAppIntent(applicationContext)
        val manager = NotificationManagerCompat.from(applicationContext)

        // 1. Bill & Warranty fading alerts (60, 30, 14, 7, 1 days + extended warranty cutoff + overdue up to 7d)
        val dueNow = state.lifecycles
            .filter { it.doneAtIso == null && it.lastNotifiedDate != today }
            .map { it to DateUtilsIst.diffDays(today, it.dueDate) }
            .filter { (lc, days) ->
                when {
                    days < 0L -> days >= -7L
                    days == 0L -> true
                    days <= 60L -> days.toInt() in lc.remindDays
                    else -> false
                }
            }
            .sortedBy { it.second }
            .take(3)

        val notifiedLifecycleIds = mutableListOf<String>()
        dueNow.forEach { (lc, daysLeft) ->
            val (title, body) = when (lc.kind) {
                LifecycleKind.WARRANTY -> when {
                    daysLeft < 0L -> "Warranty ended ${-daysLeft}d ago" to "${lc.title} — save bill for paid service quotes."
                    daysLeft == 0L -> "Warranty ends today" to "${lc.title} — report any defect to the shopkeeper or brand now."
                    daysLeft == 1L -> "Warranty fades tomorrow" to "${lc.title} — do a quick manual checkup before cover ends."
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
            notify(manager, lc.id.hashCode(), title, body, pi)
            notifiedLifecycleIds += lc.id
        }
        if (notifiedLifecycleIds.isNotEmpty()) {
            repo.markLifecyclesNotified(notifiedLifecycleIds, today)
        }

        // 2. Bill asset lifespan completion alerts (75%, 85%, 95% — warns BEFORE expiry)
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
                    notify(manager, ("asset-life-" + asset.id).hashCode(), title, body, pi)
                    repo.markAssetLifecycleAlert(asset.id, hit)
                }
            }

        // 3. Product Analyzer lifecycle completion alerts (75%, 85%, 95%)
        var pendingDailyTasks = 0
        val nudgeProductIds = mutableListOf<String>()
        state.analyzedProducts.forEach { prod ->
            val hit = milestones.lastOrNull { prod.lifeUsedPercent >= it } ?: 0
            if (hit > prod.lastLifecycleAlertPercent) {
                val title = if (hit >= 95) "${prod.productName} almost complete" else "${prod.productName} at ${hit}% life"
                val body = "~${prod.estimatedRemainingDays} days left based on your usage. Check it now or refresh your Analyzer plan."
                notify(manager, ("anl-life-" + prod.id).hashCode(), title, body, pi)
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

        // 4. Consolidated gentle daily tracker nudge (max 1 notification per day)
        if (pendingDailyTasks > 0) {
            val summary = if (nudgeProductIds.size == 1) {
                val only = state.analyzedProducts.first { it.id == nudgeProductIds.first() }
                "$pendingDailyTasks quick care step(s) for ${only.productName} today."
            } else {
                "$pendingDailyTasks quick care steps across ${nudgeProductIds.size} daily products."
            }
            notify(manager, DAILY_NUDGE_ID, "Daily care plan ready", summary, pi)
            nudgeProductIds.forEach { pid ->
                repo.markAnalyzedProductAlert(pid, milestonePercent = 0, dailyNudgeDate = today)
            }
        }

        return Result.success()
    }

    private fun notify(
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            manager.notify(id, notif)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }

    companion object {
        const val CHANNEL_ID = "billsafe_deadlines"
        private const val WORK_NAME = "billsafe_daily_deadlines"
        private const val DAILY_NUDGE_ID = 9001

        fun hasNotificationPermission(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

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
            if (!hasNotificationPermission(context)) return false
            ensureChannel(context)
            val body = "BillSafe alerts are live: warranty fading, product completion (75/85/95%), and daily care nudges."
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Smart alerts active")
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openAppIntent(context))
                .setAutoCancel(true)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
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
