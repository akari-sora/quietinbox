package dev.quietinbox.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.platform.backup.BackupOperation
import dev.quietinbox.platform.backup.BackupResult

@Composable
fun backupRunningText(operation: BackupOperation): String =
    stringResource(if (operation == BackupOperation.EXPORT) R.string.backup_export_running else R.string.backup_import_running)

/** How a backup or a restore ended. */
@Composable
fun backupResultText(result: BackupResult): String = when (result) {
    is BackupResult.Ok -> buildString {
        append(stringResource(R.string.backup_result_ok, result.counts.conversations, result.counts.messages, result.counts.media))
        if (result.skippedMedia > 0) append(" ").append(pluralStringResource(R.plurals.backup_result_partial_media, result.skippedMedia, result.skippedMedia))
        if (result.mediaNotRestored > 0) append(" ").append(pluralStringResource(R.plurals.restore_result_partial_media, result.mediaNotRestored, result.mediaNotRestored))
        if (!result.restorable) append(" ").append(stringResource(R.string.backup_result_not_restorable))
    }
    is BackupResult.Failed -> stringResource(
        when (result.reason) {
            BackupResult.Reason.NO_RECOVERY_KEY, BackupResult.Reason.KEY_UNAVAILABLE -> R.string.backup_failed_no_key
            BackupResult.Reason.WRONG_KEY_OR_TAMPERED -> R.string.backup_failed_key
            BackupResult.Reason.CORRUPT -> R.string.backup_failed_corrupt
            BackupResult.Reason.TRUNCATED -> R.string.backup_failed_truncated
            BackupResult.Reason.IO -> if (result.fileLeft) R.string.backup_failed_io else R.string.backup_export_failed
            BackupResult.Reason.BAD_HEADER -> R.string.backup_failed_io
            BackupResult.Reason.UNSUPPORTED_VERSION -> R.string.backup_failed_version
            BackupResult.Reason.COUNT_MISMATCH -> R.string.backup_failed_counts
            BackupResult.Reason.TOO_LARGE -> R.string.backup_failed_too_large
            BackupResult.Reason.VAULT_UNAVAILABLE -> R.string.backup_failed_vault
            BackupResult.Reason.MAINTENANCE -> R.string.backup_failed_maintenance
            BackupResult.Reason.LOW_SPACE -> R.string.backup_failed_low_space
            BackupResult.Reason.ABORTED -> R.string.backup_stopped
            BackupResult.Reason.EXPORT_ABORTED -> if (result.fileLeft) R.string.backup_export_stopped else R.string.backup_export_stopped_clean
        },
    )
}

/** Whether the line says more than "Done": such a one waits until the user has closed it. */
val BackupResult.hasToBeRead: Boolean
    get() = this !is BackupResult.Ok || skippedMedia > 0 || mediaNotRestored > 0 || !restorable
