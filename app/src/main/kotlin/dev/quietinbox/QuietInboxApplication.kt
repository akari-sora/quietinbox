package dev.quietinbox

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import dev.quietinbox.platform.backup.BackupService
import dev.quietinbox.platform.storage.repo.SearchIndexUpgrade
import dev.quietinbox.platform.storage.retention.RetentionService
import dev.quietinbox.platform.storage.settings.AppLanguage
import dev.quietinbox.reminders.ReminderScheduler
import javax.inject.Inject

@HiltAndroidApp
class QuietInboxApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var reminders: ReminderScheduler

    @Inject
    lateinit var retention: RetentionService

    @Inject
    lateinit var searchIndex: SearchIndexUpgrade

    /** Made with the process: it removes what a backup left in the cache when its process was killed. */
    @Inject
    lateinit var backups: BackupService

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        AppLanguage.moveToSystem(this)
        RetentionService.schedule(this)
        reminders.reschedule()
        retention.start()
        searchIndex.start()
    }
}
