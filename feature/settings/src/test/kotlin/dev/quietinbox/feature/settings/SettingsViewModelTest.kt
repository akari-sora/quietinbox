package dev.quietinbox.feature.settings

import dev.quietinbox.core.model.BuildInfo
import dev.quietinbox.platform.backup.BackupOperation
import dev.quietinbox.platform.backup.BackupService
import dev.quietinbox.platform.backup.BackupState
import dev.quietinbox.platform.backup.ReadableExportService
import dev.quietinbox.platform.backup.ReadableExportState
import dev.quietinbox.platform.storage.retention.RetentionService
import dev.quietinbox.platform.storage.settings.AppSettings
import dev.quietinbox.platform.storage.settings.ScreenLock
import dev.quietinbox.platform.storage.settings.SettingsRepository
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout

class SettingsViewModelTest : FunSpec({
    beforeSpec { Dispatchers.setMain(Dispatchers.Unconfined) }
    afterSpec { Dispatchers.resetMain() }

    /** [oldCopies]: how many copies each shorter period would delete at once. */
    class Phone(var screenLock: Boolean = true, oldCopies: Map<Int, Int> = emptyMap()) {
        val stored = MutableStateFlow(AppSettings())
        val settings = mockk<SettingsRepository> {
            every { settings } returns stored
            coEvery { current() } answers { stored.value }
            coEvery { setUiLock(any()) } answers { stored.update { it.copy(uiLockEnabled = firstArg()) } }
        }
        val backups = MutableStateFlow(BackupState())
        val backup = mockk<BackupService>(relaxed = true) { every { state } returns backups }
        val changed = ArrayList<Int>()
        val retention = mockk<RetentionService> {
            every { observeOutliving(any()) } returns flowOf(0)
            coEvery { wouldDelete(any(), any()) } answers { oldCopies[firstArg()] ?: 0 }
            coEvery { changePeriod(any(), any()) } answers { changed += firstArg<Int>(); true }
        }
        val viewModel = SettingsViewModel(
            context = mockk(relaxed = true),
            settings = settings,
            backup = backup,
            readable = mockk<ReadableExportService> { every { state } returns MutableStateFlow(ReadableExportState()) },
            vault = mockk(relaxed = true),
            reminders = mockk(relaxed = true),
            demoData = mockk(relaxed = true),
            screenLock = mockk<ScreenLock> { every { isSet() } answers { this@Phone.screenLock } },
            retention = retention,
            buildInfo = BuildInfo(debug = false, flavor = ""),
        )

        suspend fun state(wanted: (SettingsUiState) -> Boolean) = withTimeout(5_000) { viewModel.state.first(wanted) }
    }

    test("without a screen lock the app lock is refused, with the reason") {
        val phone = Phone(screenLock = false)
        phone.viewModel.setUiLock(true)
        phone.state { it.screenLockMissing }.settings.uiLockEnabled shouldBe false
        phone.stored.value.uiLockEnabled shouldBe false
        phone.viewModel.dismissScreenLockMissing()
        phone.state { !it.screenLockMissing }
    }

    test("with a screen lock the app lock goes on") {
        val phone = Phone()
        phone.viewModel.setUiLock(true)
        phone.state { it.settings.uiLockEnabled }.let {
            it.screenLockMissing shouldBe false
            it.screenLockSet shouldBe true
        }
    }

    test("a screen lock removed later is noticed on the way back, and the switch can still go off") {
        val phone = Phone()
        phone.viewModel.setUiLock(true)
        phone.screenLock = false
        phone.viewModel.refresh()
        phone.state { !it.screenLockSet }.settings.uiLockEnabled shouldBe true
        phone.viewModel.setUiLock(false)
        phone.state { !it.settings.uiLockEnabled }.screenLockMissing shouldBe false
    }

    test("a longer period, and a shorter one that deletes nothing, apply without a question") {
        val phone = Phone(oldCopies = mapOf(365 to 9))
        phone.viewModel.setRetentionDays(365)
        phone.viewModel.setRetentionDays(7)
        phone.state { it.retentionSettled == 2 }.retentionQuestion shouldBe null
        phone.changed shouldBe listOf(365, 7)
    }

    test("a shorter period that deletes copies asks with their number, and a no changes nothing") {
        val phone = Phone(oldCopies = mapOf(7 to 12))
        phone.viewModel.setRetentionDays(7)
        phone.state { it.retentionQuestion != null }.retentionQuestion shouldBe RetentionQuestion(days = 7, copies = 12)
        phone.changed shouldBe emptyList()
        phone.viewModel.answerRetention(agreed = false)
        phone.state { it.retentionSettled == 1 }.retentionQuestion shouldBe null
        phone.changed shouldBe emptyList()
        phone.viewModel.setRetentionDays(7)
        phone.viewModel.answerRetention(agreed = true)
        phone.state { it.retentionSettled == 2 }
        phone.changed shouldBe listOf(7)
    }

    test("a backup that was started before the page was opened is shown on it and blocks a second one") {
        val phone = Phone()
        phone.backups.value = BackupState(running = BackupOperation.EXPORT)
        phone.state { it.backupInProgress }.let {
            it.backupOperation shouldBe BackupOperation.EXPORT
            it.busy shouldBe true
        }
    }

    test("the same period again ends the copies that outlive it, after the question") {
        val phone = Phone(oldCopies = mapOf(30 to 4))
        phone.viewModel.setRetentionDays(30)
        phone.state { it.retentionQuestion != null }.retentionQuestion shouldBe RetentionQuestion(days = 30, copies = 4)
    }
})
