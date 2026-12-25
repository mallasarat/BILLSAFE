package `in`.billsafe.app

import android.app.Application
import `in`.billsafe.app.core.BrandGuides
import `in`.billsafe.app.core.Cpa2019Engine
import `in`.billsafe.app.data.AmplifySyncClient
import `in`.billsafe.app.data.CrashReporter
import `in`.billsafe.app.data.VaultRepository
import `in`.billsafe.app.notifications.DeadlineReminderWorker

class BillSafeApp : Application() {
    lateinit var repository: VaultRepository
        private set

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        AmplifySyncClient.initialize(this)
        BrandGuides.init(this)
        Cpa2019Engine.init(this)
        repository = VaultRepository(this)
        DeadlineReminderWorker.ensureChannel(this)

        if (repository.getCurrentState().profile.localPushReminders) {
            DeadlineReminderWorker.schedule(this)
        } else {
            DeadlineReminderWorker.cancel(this)
        }
    }
}
