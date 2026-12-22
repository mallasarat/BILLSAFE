package `in`.billsafe.app

import android.app.Application
import `in`.billsafe.app.data.VaultRepository
import `in`.billsafe.app.notifications.DeadlineReminderWorker

class BillSafeApp : Application() {
    lateinit var repository: VaultRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = VaultRepository(this)
        DeadlineReminderWorker.ensureChannel(this)

        if (repository.getCurrentState().profile.localPushReminders) {
            DeadlineReminderWorker.schedule(this)
        } else {
            DeadlineReminderWorker.cancel(this)
        }
    }
}
