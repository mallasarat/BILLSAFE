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
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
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
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

data class PlannedLocalReminder(
    val lifecycle: LifecycleRecord,
    val daysLeft: Long,
    val dedupeKey: String
)

/**
 * Pure Kotlin IST reminder planning & scheduling logic matching `packages/core/src/reminders.ts`.
 * Kept Android-free so JUnit tests verify IST rollover and duplicate suppression directly.
 */
object ReminderScheduler {
    const val MAX_STORED_DEDUPE_KEYS = 400
    const val DEFAULT_TARGET_HOUR_IST = 9
    const val DEFAULT_TARGET_MINUTE_IST = 0

    fun todayIst(now: Instant): String = now.atZone(DateUtilsIst.IST_ZONE).toLocalDate().toString()

    fun buildDedupeKey(
        uid: String?,
        lifecycleId: String,
        kind: LifecycleKind,
        dateIst: String,
        daysLeft: Long
    ): String {
        val safeUid = uid?.takeIf { it.isNotBlank() } ?: "local"
        return "$safeUid:$lifecycleId:${kind.name.lowercase()}:local_push:$dateIst:$daysLeft"
    }

    /** Returns the positive delay (in ms) until the next occurrence of targetHourIst:targetMinuteIst in IST. */
    fun computeInitialDelayToIstMs(
        now: Instant,
        targetHourIst: Int = DEFAULT_TARGET_HOUR_IST,
        targetMinuteIst: Int = DEFAULT_TARGET_MINUTE_IST
    ): Long {
        val nowIst: ZonedDateTime = now.atZone(DateUtilsIst.IST_ZONE)
        var next = nowIst.toLocalDate().atTime(targetHourIst, targetMinuteIst).atZone(DateUtilsIst.IST_ZONE)
        if (!next.isAfter(nowIst)) {
            next = next.plusDays(1)
        }
        return Duration.between(nowIst, next).toMillis().coerceAtLeast(60_000L)
    }

    fun planDueLifecycles(
        uid: String?,
        lifecycles: List<LifecycleRecord>,
        sentDedupeKeys: Set<String>,
        todayIst: String,
        defaultRemindDays: List<Int> = listOf(30, 7, 1),
        overdueGraceDays: Long = 7L,
        maxItems: Int = 3
    ): List<PlannedLocalReminder> {
        return lifecycles
            .filter { it.doneAtIso == null && it.lastNotifiedDate != todayIst && it.dueDate.length >= 10 }
            .mapNotNull { lc ->
                val days = DateUtilsIst.diffDays(todayIst, lc.dueDate)
                val remindDays = if (lc.remindDays.isNotEmpty()) lc.remindDays else defaultRemindDays
                val shouldNotify = when {
                    days < 0L -> days >= -overdueGraceDays
                    days == 0L -> true
                    days <= 60L -> days.toInt() in remindDays
                    else -> false
                }
                if (!shouldNotify) return@mapNotNull null
                val key = buildDedupeKey(uid, lc.id, lc.kind, todayIst, days)
                if (key in sentDedupeKeys) return@mapNotNull null
                PlannedLocalReminder(lifecycle = lc, daysLeft = days, dedupeKey = key)
            }
            .sortedWith(compareBy<PlannedLocalReminder> { it.daysLeft }.thenBy { it.lifecycle.title })
            .take(maxItems)
    }

    fun trimDedupeKeys(existing: List<String>, added: List<String>, maxKeys: Int = MAX_STORED_DEDUPE_KEYS): List<String> {
        val ordered = LinkedHashSet<String>()
        existing.forEach { if (it.isNotBlank()) ordered.add(it) }
        added.forEach { if (it.isNotBlank()) ordered.add(it) }
        val all = ordered.toList()
        return if (all.size > maxKeys) all.takeLast(maxKeys) else all
    }
}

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
        val today = ReminderScheduler.todayIst(Instant.now())
        val uid = state.ownerUid
        val pi = openAppIntent(applicationContext)
        val manager = NotificationManagerCompat.from(applicationContext)
        val sentKeys = loadSentDedupeKeys(applicationContext)
        val newlySentKeys = mutableListOf<String>()

        // 1. Bill & Warranty alerts using IST date + deterministic dedupeKey ledger
        val dueNow = ReminderScheduler.planDueLifecycles(
            uid = uid,
            lifecycles = state.lifecycles,
            sentDedupeKeys = sentKeys,
            todayIst = today,
            defaultRemindDays = state.profile.defaultRemindDays
        )

        val notifiedLifecycleIds = mutableListOf<String>()
        dueNow.forEach { planned ->
            val lc = planned.lifecycle
            val daysLeft = planned.daysLeft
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
            if (notify(manager, lc.id.hashCode(), title, body, pi)) {
                notifiedLifecycleIds += lc.id
                newlySentKeys += planned.dedupeKey
            }
        }
        if (notifiedLifecycleIds.isNotEmpty()) {
            repo.markLifecyclesNotified(notifiedLifecycleIds, today)
        }

        // 2. Bill asset lifespan completion alerts (75%, 85%, 95% — warns BEFORE expiry)
        val milestones = listOf(75, 85, 95)
        val safeUid = uid?.takeIf { it.isNotBlank() } ?: "local"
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
                val key = "asset-life:$safeUid:${asset.id}:$hit"
                if (hit > asset.lastLifecycleAlertPercent && key !in sentKeys) {
                    val title = if (hit >= 95) "${asset.name} nearly complete" else "${asset.name} at ${hit}% life"
                    val body = when {
                        hit >= 95 -> "Estimated life is almost used up (~${health.remainingMonths} mo left). Plan replacement or inspect it."
                        else -> "Nearing completion (~${health.remainingMonths} mo left). Schedule a manual checkup to stretch its life."
                    }
                    if (notify(manager, ("asset-life-" + asset.id).hashCode(), title, body, pi)) {
                        newlySentKeys += key
                        repo.markAssetLifecycleAlert(asset.id, hit)
                    }
                }
            }

        // 3. Product Analyzer lifecycle completion alerts (75%, 85%, 95%)
        var pendingDailyTasks = 0
        val nudgeProductIds = mutableListOf<String>()
        state.analyzedProducts.forEach { prod ->
            val hit = milestones.lastOrNull { prod.lifeUsedPercent >= it } ?: 0
            val lifeKey = "anl-life:$safeUid:${prod.id}:$hit"
            if (hit > prod.lastLifecycleAlertPercent && lifeKey !in sentKeys) {
                val title = if (hit >= 95) "${prod.productName} almost complete" else "${prod.productName} at ${hit}% life"
                val body = "~${prod.estimatedRemainingDays} days left based on your usage. Check it now or refresh your Analyzer plan."
                if (notify(manager, ("anl-life-" + prod.id).hashCode(), title, body, pi)) {
                    newlySentKeys += lifeKey
                    repo.markAnalyzedProductAlert(prod.id, hit)
                }
            }

            val dueTodayCount = prod.dailyPlan.count {
                it.frequency.equals("Daily", ignoreCase = true) && today !in it.completedDates
            }
            if (dueTodayCount > 0 && prod.lastDailyNudgeDate != today) {
                pendingDailyTasks += dueTodayCount
                nudgeProductIds += prod.id
            }
        }

        // 4. Consolidated gentle daily tracker nudge (max 1 notification per IST day)
        val dailyNudgeKey = "daily-nudge:$safeUid:$today"
        if (pendingDailyTasks > 0 && dailyNudgeKey !in sentKeys) {
            val summary = if (nudgeProductIds.size == 1) {
                val only = state.analyzedProducts.first { it.id == nudgeProductIds.first() }
                "$pendingDailyTasks quick care step(s) for ${only.productName} today."
            } else {
                "$pendingDailyTasks quick care steps across ${nudgeProductIds.size} daily products."
            }
            if (notify(manager, DAILY_NUDGE_ID, "Daily care plan ready", summary, pi)) {
                newlySentKeys += dailyNudgeKey
                nudgeProductIds.forEach { pid ->
                    repo.markAnalyzedProductAlert(pid, milestonePercent = 0, dailyNudgeDate = today)
                }
            }
        }

        if (newlySentKeys.isNotEmpty()) {
            saveSentDedupeKeys(applicationContext, sentKeys.toList(), newlySentKeys)
        }

        return Result.success()
    }

    private fun notify(
        manager: NotificationManagerCompat,
        id: Int,
        title: String,
        body: String,
        pi: PendingIntent
    ): Boolean {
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
            return false
        }
        return try {
            manager.notify(id, notif)
            true
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
            false
        }
    }

    companion object {
        const val CHANNEL_ID = "billsafe_deadlines"
        private const val WORK_NAME = "billsafe_daily_deadlines"
        private const val IMMEDIATE_WORK_NAME = "billsafe_deadlines_now"
        private const val DAILY_NUDGE_ID = 9001
        private const val DEDUPE_PREFS = "billsafe_reminder_dedupe_v1"
        private const val DEDUPE_KEY_LIST = "sent_keys"

        private fun loadSentDedupeKeys(context: Context): Set<String> {
            val prefs = context.getSharedPreferences(DEDUPE_PREFS, Context.MODE_PRIVATE)
            val raw = prefs.getString(DEDUPE_KEY_LIST, null).orEmpty()
            if (raw.isBlank()) return emptySet()
            return raw.lineSequence().filter { it.isNotBlank() }.toSet()
        }

        private fun saveSentDedupeKeys(context: Context, existing: List<String>, added: List<String>) {
            val trimmed = ReminderScheduler.trimDedupeKeys(existing, added)
            context.getSharedPreferences(DEDUPE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(DEDUPE_KEY_LIST, trimmed.joinToString("\n"))
                .apply()
        }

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
            val initialDelayMs = ReminderScheduler.computeInitialDelayToIstMs(Instant.now())
            val work = PeriodicWorkRequestBuilder<DeadlineReminderWorker>(12, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                work
            )
        }

        fun enqueueImmediateCheck(context: Context) {
            val req = OneTimeWorkRequestBuilder<DeadlineReminderWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
