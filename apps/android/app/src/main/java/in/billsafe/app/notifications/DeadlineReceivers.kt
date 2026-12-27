package `in`.billsafe.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import `in`.billsafe.app.BillSafeApp
import `in`.billsafe.app.core.DateUtilsIst
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Handles Done & Snooze taps directly from BillSafe deadline notifications. */
class DeadlineActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val lifecycleId = intent.getStringExtra(EXTRA_LIFECYCLE_ID) ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, lifecycleId.hashCode())
        val action = intent.action ?: return
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = (context.applicationContext as BillSafeApp).repository
                when (action) {
                    ACTION_DONE -> repo.toggleLifecycleDone(lifecycleId)
                    ACTION_SNOOZE -> {
                        val todayInTz = DateUtilsIst.todayIso(repo.getCurrentState().profile.timezone)
                        repo.snoozeLifecycle(lifecycleId, days = 1L, baseDateIso = todayInTz)
                    }
                }
                NotificationManagerCompat.from(context).cancel(notifId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DONE = "in.billsafe.app.ACTION_DEADLINE_DONE"
        const val ACTION_SNOOZE = "in.billsafe.app.ACTION_DEADLINE_SNOOZE"
        const val EXTRA_LIFECYCLE_ID = "lifecycle_id"
        const val EXTRA_NOTIF_ID = "notif_id"
    }
}

/** Reschedules local deadline reminders after phone restart, app update, or timezone/clock change. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED
        ) {
            DeadlineReminderWorker.schedule(context, checkImmediately = true)
        }
    }
}
