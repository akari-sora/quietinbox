package dev.quietinbox.debug

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.quietinbox.platform.backup.BackupService
import dev.quietinbox.platform.storage.repo.DemoData
import dev.quietinbox.platform.storage.settings.SettingsRepository

/**
 * What the instrumented tests of the whole app set and read behind its screens. They run in the
 * real application, so they need the parts that application made. Debug source set only.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppParts {
    fun settings(): SettingsRepository
    fun demoData(): DemoData
    fun backups(): BackupService
}
