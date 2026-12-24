package dev.quietinbox.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.quietinbox.core.model.BuildInfo
import dev.quietinbox.platform.backup.BackupOperation
import dev.quietinbox.platform.backup.BackupService
import dev.quietinbox.platform.backup.ReadableExportService
import dev.quietinbox.platform.crypto.KeyResult
import dev.quietinbox.platform.storage.repo.DemoData
import dev.quietinbox.platform.storage.repo.ResetResult
import dev.quietinbox.platform.storage.repo.VaultRepository
import dev.quietinbox.platform.storage.retention.RetentionService
import dev.quietinbox.platform.storage.settings.AppSettings
import dev.quietinbox.platform.storage.settings.ScreenLock
import dev.quietinbox.platform.storage.settings.SettingsRepository
import dev.quietinbox.platform.storage.settings.ThemeMode
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val versionName: String = "",
    val recoveryKey: String? = null,
    val busy: Boolean = false,
    /** Set only while an export or import is running; abort must not cancel delete-everything. */
    val backupOperation: BackupOperation? = null,
    /** Set when "delete everything" did not complete; names the step that failed. */
    val resetFailedStep: String? = null,
    /** A readable export is being written; it has its own flag because Stop belongs to backups. */
    val readableRunning: Boolean = false,
    /** Gates the Developer section; false in every release build. */
    val developerTools: Boolean = false,
    val lastDemo: DemoResult? = null,
    /** Whether the phone has a PIN, pattern or password; without one the app lock asks for nothing. */
    val screenLockSet: Boolean = true,
    /** The app lock was refused because the phone has no screen lock, until the user has read it. */
    val screenLockMissing: Boolean = false,
    /** A shorter period that would delete copies at once, until the user has answered. */
    val retentionQuestion: RetentionQuestion? = null,
    /** Counts the answers and changes, so that the slider goes back to the period that is set. */
    val retentionSettled: Int = 0,
    /** Saved copies older than the period that is set. */
    val outliving: Int = 0,
) {
    val backupInProgress: Boolean get() = backupOperation != null
}

/** [copies] would be deleted at once by a period of [days]. */
data class RetentionQuestion(val days: Int, val copies: Int)

/** Outcome of a developer demo action, mapped to a localised string by the screen. */
sealed interface DemoResult {
    data class Seeded(val conversations: Int, val messages: Int) : DemoResult
    data object Cleared : DemoResult
    data class Failed(val reason: String) : DemoResult
}

/** Hooks the app module implements for reminder scheduling (kept out of the feature module). */
interface ReminderScheduling {
    fun reschedule()
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val backup: BackupService,
    private val readable: ReadableExportService,
    private val vault: VaultRepository,
    private val reminders: ReminderScheduling,
    private val demoData: DemoData,
    private val screenLock: ScreenLock,
    private val retention: RetentionService,
    buildInfo: BuildInfo,
) : ViewModel() {
    private val local = MutableStateFlow(SettingsUiState(versionName = versionName(), developerTools = buildInfo.debug, screenLockSet = screenLock.isSet()))

    val state: StateFlow<SettingsUiState> = combine(settings.settings, local, readable.state, backup.state, retention.observeOutliving().onStart { emit(0) }) { s, l, r, b, old ->
        l.copy(settings = s, busy = l.busy || r.running || b.running != null, readableRunning = r.running, backupOperation = b.running, outliving = old)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    private fun versionName(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    }.getOrDefault("")

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settings.setThemeMode(mode) }
    fun setDynamicColor(v: Boolean) = viewModelScope.launch { settings.setDynamicColor(v) }
    fun setReduceMotion(v: Boolean) = viewModelScope.launch { settings.setReduceMotion(v) }

    /** Refused without a screen lock: the switch would stand on while the app opens for anyone. */
    fun setUiLock(v: Boolean) {
        val possible = screenLock.isSet()
        local.update { it.copy(screenLockSet = possible, screenLockMissing = v && !possible) }
        if (!v || possible) viewModelScope.launch { settings.setUiLock(v) }
    }

    fun dismissScreenLockMissing() = local.update { it.copy(screenLockMissing = false) }

    fun openScreenLockSettings(from: Context) = screenLock.openSettings(from)

    /** On every return to the page: the screen lock is set and removed outside this app. */
    fun refresh() = local.update { it.copy(screenLockSet = screenLock.isSet()) }

    fun setScreenshotProtection(v: Boolean) = viewModelScope.launch { settings.setScreenshotProtection(v) }

    /** A longer period applies at once. A shorter one, or the same again, asks first when copies would go. */
    fun setRetentionDays(days: Int) {
        viewModelScope.launch {
            val shorter = days <= settings.current().retentionDays
            val copies = if (shorter) retention.wouldDelete(days, System.currentTimeMillis()) else 0
            if (copies > 0) local.update { it.copy(retentionQuestion = RetentionQuestion(days, copies)) } else changePeriod(days)
        }
    }

    fun answerRetention(agreed: Boolean) {
        val question = local.getAndUpdate { it.copy(retentionQuestion = null) }.retentionQuestion ?: return
        if (agreed) viewModelScope.launch { changePeriod(question.days) } else local.update { it.copy(retentionSettled = it.retentionSettled + 1) }
    }

    private suspend fun changePeriod(days: Int) = try {
        retention.changePeriod(days, System.currentTimeMillis())
    } finally {
        local.update { it.copy(retentionSettled = it.retentionSettled + 1) }
    }

    fun setJournalTtl(h: Int) = viewModelScope.launch { settings.setJournalTtlHours(h) }
    fun setMediaCopy(v: Boolean) = viewModelScope.launch { settings.setMediaCopy(v) }
    fun acceptMediaDisclosure() = viewModelScope.launch { settings.setMediaDisclosureAccepted(true) }
    fun setReminders(v: Boolean) = viewModelScope.launch { settings.setReminders(v); reminders.reschedule() }
    fun setReminderTime(h: Int, m: Int) = viewModelScope.launch { settings.setReminderTime(h, m); reminders.reschedule() }
    fun toggleReminderDay(day: Int) = viewModelScope.launch {
        val days = state.value.settings.reminderWeekdays
        settings.setReminderWeekdays(if (day in days) days - day else days + day)
        reminders.reschedule()
    }

    fun showRecoveryKey() = viewModelScope.launch(Dispatchers.IO) {
        val text = (backup.recoveryKeyText() as? KeyResult.Ok)?.value ?: ""
        local.update { it.copy(recoveryKey = text) }
    }

    fun hideRecoveryKey() = local.update { it.copy(recoveryKey = null) }

    fun acknowledgeRecoveryKey() = viewModelScope.launch { settings.setRecoveryKeyAcknowledged(true) }

    /** Goes on when this page is left; how it ended is said over every page. */
    fun export(target: Uri) = backup.startExport(target, state.value.versionName)

    /** Every conversation as an unencrypted file people can read. */
    fun exportReadable(target: Uri, html: Boolean) = readable.start(target, html)

    fun import(source: Uri, key: String) = backup.startImport(source, key)

    /** Stops an in-progress export or import only; does not cancel "Delete everything". */
    fun abortBackup() = backup.abort()

    /**
     * Debug-only: fills the vault with invented conversations. The screen only offers this when
     * [SettingsUiState.developerTools] is true, and the repository writes nothing but demo-tagged
     * rows, so a mis-tap cannot disturb captured data.
     */
    fun seedDemo() = demoAction {
        val counts = demoData.seed()
        DemoResult.Seeded(counts.conversations, counts.messages)
    }

    /** Debug-only: removes every demo-tagged row, leaving captured copies alone. */
    fun clearDemo() = demoAction { demoData.clear(); DemoResult.Cleared }

    /**
     * Shared plumbing for the two developer actions. A locked vault is the expected failure and is
     * reported in the snackbar; cancellation is propagated, never turned into a result.
     */
    private fun demoAction(block: suspend () -> DemoResult) = viewModelScope.launch {
        local.update { it.copy(busy = true, lastDemo = null) }
        val result = try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Throwable) {
            DemoResult.Failed(failure::class.java.simpleName)
        }
        local.update { it.copy(busy = false, lastDemo = result) }
    }

    fun clearDemoResult() = local.update { it.copy(lastDemo = null) }

    /**
     * "Done" is only reported when every step of the reset was verified (QI-SEC-003); otherwise
     * the failed step is shown and the user stays on this screen. A backup or a restore that runs
     * is stopped first. Leaving the page does not stop the deletion halfway.
     */
    fun deleteEverything(onDone: () -> Unit) = viewModelScope.launch {
        local.update { it.copy(busy = true, resetFailedStep = null) }
        val result = try {
            withContext(NonCancellable) {
                val forgotten = backup.stopAndForget()
                val reset = vault.deleteEverything()
                if (reset is ResetResult.Done && !forgotten) ResetResult.Failed("backup") else reset
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Throwable) {
            // The class name is not a step the user can act on; the screen shows a generic message.
            ResetResult.Failed("unexpected:" + failure::class.java.simpleName)
        }
        local.update { it.copy(busy = false, resetFailedStep = (result as? ResetResult.Failed)?.step) }
        if (result is ResetResult.Done) onDone()
    }

    fun clearResetResult() = local.update { it.copy(resetFailedStep = null) }
}
