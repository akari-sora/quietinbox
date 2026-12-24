package dev.quietinbox.feature.settings

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.components.DeleteVaultDialog
import dev.quietinbox.core.designsystem.components.DialogBody
import dev.quietinbox.core.designsystem.components.SectionHeader
import dev.quietinbox.core.designsystem.components.TimeFormat
import dev.quietinbox.core.designsystem.components.currentLocale
import dev.quietinbox.core.designsystem.components.numberText
import dev.quietinbox.core.designsystem.components.rememberReadableExport
import dev.quietinbox.core.designsystem.components.textWidth
import dev.quietinbox.platform.backup.BackupOperation
import dev.quietinbox.platform.storage.settings.AppLanguage
import dev.quietinbox.platform.storage.settings.ThemeMode
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    onDeletedEverything: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val s = state.settings
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    var mediaDisclosure by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    // Outlives the app lock, which more than 15 seconds in the file picker is enough for. The typed key does not.
    var importDialog by rememberSaveable { mutableStateOf<android.net.Uri?>(null) }
    var timeDialog by remember { mutableStateOf(false) }
    var limitations by remember { mutableStateOf(false) }
    var licenses by remember { mutableStateOf(false) }
    var privacy by rememberSaveable { mutableStateOf(false) }

    val fileName = stringResource(R.string.backup_file_name, LocalDate.now().toString())
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) viewModel.export(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importDialog = uri
    }

    val htmlFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri -> if (uri != null) viewModel.exportReadable(uri, html = true) }
    val csvFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> if (uri != null) viewModel.exportReadable(uri, html = false) }
    val openReadable = rememberReadableExport(htmlFile::launch, csvFile::launch)

    val activity = LocalActivity.current
    DisposableEffect(Unit) {
        // The view model outlives the app lock; the key it shows must not.
        onDispose { if (activity?.isChangingConfigurations != true) viewModel.hideRecoveryKey() }
    }
    var languageDialog by rememberSaveable { mutableStateOf(false) }
    // Read again after the dialog: from Android 13 on the system may also change it in its own settings.
    val language = remember(languageDialog, LocalConfiguration.current) { activity?.let(AppLanguage::current) }
    if (languageDialog && activity != null) {
        LanguageDialog(
            current = language,
            onDismiss = { languageDialog = false },
            onChoose = {
                languageDialog = false
                AppLanguage.choose(activity, it)
            },
        )
    }

    val demoText = demoResultText(state.lastDemo)
    LaunchedEffect(state.lastDemo) {
        if (state.lastDemo != null && demoText != null) {
            snackbar.showSnackbar(demoText)
            viewModel.clearDemoResult()
        }
    }

    val resetFailedText = state.resetFailedStep?.let { step ->
        val stepName = when (step) {
            "database" -> stringResource(R.string.delete_everything_step_database)
            "media" -> stringResource(R.string.delete_everything_step_media)
            "keys" -> stringResource(R.string.delete_everything_step_keys)
            "reopen" -> stringResource(R.string.delete_everything_step_reopen)
            else -> stringResource(R.string.delete_everything_step_unexpected)
        }
        stringResource(R.string.delete_everything_failed, stepName)
    }
    LaunchedEffect(state.resetFailedStep) {
        if (resetFailedText != null) {
            snackbar.showSnackbar(resetFailedText)
            viewModel.clearResetResult()
        }
    }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { LargeFlexibleTopAppBar(title = { Text(stringResource(R.string.settings_title)) }, scrollBehavior = scrollBehavior) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 96.dp),
        ) {
            item { SectionHeader(stringResource(R.string.section_appearance)) }
            item {
                ListItem(
                    modifier = Modifier.clickable(onClickLabel = stringResource(R.string.language_title)) { languageDialog = true },
                    leadingContent = { Icon(Icons.Outlined.Language, null) },
                    headlineContent = { Text(stringResource(R.string.language_title)) },
                    supportingContent = { Text(language?.name ?: stringResource(R.string.language_system)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    Text(stringResource(R.string.theme_mode), style = MaterialTheme.typography.bodyLarge)
                    ThemeChoice(s.themeMode, viewModel::setThemeMode)
                }
            }
            if (Build.VERSION.SDK_INT >= 31) {
                item { ToggleRow(stringResource(R.string.dynamic_color), stringResource(R.string.dynamic_color_desc), s.dynamicColor, viewModel::setDynamicColor) }
            }
            item { ToggleRow(stringResource(R.string.reduce_motion), stringResource(R.string.reduce_motion_desc), s.reduceMotion, viewModel::setReduceMotion) }

            item { SectionHeader(stringResource(R.string.section_privacy)) }
            item {
                ToggleRow(
                    stringResource(R.string.ui_lock),
                    stringResource(R.string.ui_lock_desc),
                    s.uiLockEnabled,
                    viewModel::setUiLock,
                    warning = if (s.uiLockEnabled && !state.screenLockSet) stringResource(R.string.ui_lock_not_working) else null,
                )
            }
            item { ToggleRow(stringResource(R.string.screenshot_protection), stringResource(R.string.screenshot_protection_desc), s.screenshotProtection, viewModel::setScreenshotProtection) }

            item { SectionHeader(stringResource(R.string.section_retention)) }
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    RetentionChoice(s.retentionDays, state.retentionSettled, state.outliving, viewModel::setRetentionDays)
                    Text(pluralStringResource(R.plurals.journal_ttl, s.journalTtlHours, s.journalTtlHours), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (preset in listOf(6, 24, 72)) {
                            FilterChip(selected = s.journalTtlHours == preset, onClick = { viewModel.setJournalTtl(preset) }, label = { Text(stringResource(R.string.hours_short, preset)) })
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_media)) }
            item {
                ToggleRow(
                    stringResource(R.string.media_copy),
                    stringResource(R.string.media_copy_desc),
                    s.mediaCopyEnabled,
                    onChange = { enabled -> if (enabled && !s.mediaDisclosureAccepted) mediaDisclosure = true else viewModel.setMediaCopy(enabled) },
                )
            }

            item { SectionHeader(stringResource(R.string.section_reminders)) }
            item { ToggleRow(stringResource(R.string.reminders_enable), stringResource(R.string.reminders_desc), s.remindersEnabled, viewModel::setReminders) }
            if (s.remindersEnabled) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.reminder_time)) },
                        trailingContent = { TextButton(onClick = { timeDialog = true }) { Text(TimeFormat.time(s.reminderHour, s.reminderMinute, currentLocale())) } },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        Text(stringResource(R.string.reminder_days), style = MaterialTheme.typography.bodyMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (d in 1..7) {
                                FilterChip(
                                    selected = d in s.reminderWeekdays,
                                    onClick = { viewModel.toggleReminderDay(d) },
                                    label = { Text(TimeFormat.weekday(d, currentLocale())) },
                                )
                            }
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.section_backup)) }
            item {
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Key, null) },
                    headlineContent = { Text(stringResource(R.string.backup_recovery_key)) },
                    supportingContent = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.backup_recovery_key_desc))
                            if (state.recoveryKey != null) {
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest), shape = MaterialTheme.shapes.medium) {
                                    RecoveryKeyText(state.recoveryKey!!.ifBlank { "—" }, Modifier.padding(12.dp))
                                }
                                Text(stringResource(R.string.backup_key_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                // The toggle that lifts FLAG_SECURE is on this same screen, and a
                                // 56-character secret is exactly what someone screenshots.
                                if (!s.screenshotProtection) {
                                    Text(stringResource(R.string.backup_key_screenshot_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                                // Not a Row: it squeezed the second label into one syllable per line.
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { viewModel.acknowledgeRecoveryKey(); viewModel.hideRecoveryKey() }) { Text(stringResource(R.string.backup_key_ack)) }
                                    TextButton(onClick = viewModel::hideRecoveryKey) { Text(stringResource(R.string.action_hide)) }
                                }
                            } else {
                                TextButton(onClick = viewModel::showRecoveryKey) { Text(stringResource(R.string.backup_show_key)) }
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
            item {
                ActionItem(
                    icon = Icons.Outlined.Backup,
                    title = stringResource(R.string.backup_export),
                    action = stringResource(R.string.action_export),
                    onAction = { exportLauncher.launch(fileName) },
                    enabled = s.recoveryKeyAcknowledged && !state.busy,
                    running = when {
                        state.backupOperation == BackupOperation.EXPORT -> ({ BackupRunning(onStop = viewModel::abortBackup) })
                        state.busy && !state.backupInProgress && !state.readableRunning -> ({ LoadingIndicator() })
                        else -> null
                    },
                ) {
                    Text(stringResource(R.string.backup_export_desc))
                    if (!s.recoveryKeyAcknowledged) {
                        Text(stringResource(R.string.backup_export_needs_key))
                    }
                }
            }
            item {
                ActionItem(
                    icon = Icons.Outlined.Restore,
                    title = stringResource(R.string.backup_import),
                    action = stringResource(R.string.action_restore),
                    onAction = { importLauncher.launch(arrayOf("*/*")) },
                    enabled = !state.busy,
                    running = if (state.backupOperation == BackupOperation.IMPORT) ({ BackupRunning(onStop = viewModel::abortBackup) }) else null,
                ) { Text(stringResource(R.string.backup_import_desc)) }
            }

            item {
                ActionItem(
                    icon = Icons.Outlined.Description,
                    title = stringResource(R.string.readable_export),
                    action = stringResource(R.string.action_export),
                    onAction = openReadable,
                    enabled = !state.busy,
                    running = if (state.readableRunning) ({ LoadingIndicator() }) else null,
                ) { Text(stringResource(if (state.readableRunning) R.string.readable_export_running else R.string.readable_export_desc)) }
            }

            item { SectionHeader(stringResource(R.string.section_data)) }
            item {
                ActionItem(
                    icon = Icons.Outlined.DeleteForever,
                    title = stringResource(R.string.delete_everything),
                    action = stringResource(R.string.action_delete),
                    onAction = { deleteDialog = true },
                    danger = true,
                ) { Text(stringResource(R.string.delete_everything_desc)) }
            }

            item { SectionHeader(stringResource(R.string.section_about)) }
            item {
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.WifiOff, null) },
                    headlineContent = { Text(stringResource(R.string.about_version, state.versionName)) },
                    supportingContent = { Text(stringResource(R.string.about_offline)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                ActionItem(Icons.Outlined.Info, stringResource(R.string.about_limitations), stringResource(R.string.action_show), onAction = { limitations = true })
                ActionItem(Icons.Outlined.Info, stringResource(R.string.about_privacy), stringResource(R.string.action_show), onAction = { privacy = true })
                ActionItem(Icons.Outlined.Info, stringResource(R.string.about_licenses), stringResource(R.string.action_show), onAction = { licenses = true })
                Text(stringResource(R.string.about_source), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            }

            // Debug builds only: the synthetic demo vault used for screenshots and walkthroughs.
            if (state.developerTools) {
                item { SectionHeader(stringResource(R.string.section_developer)) }
                item {
                    ListItem(
                        leadingContent = { Icon(Icons.Outlined.Science, null) },
                        headlineContent = { Text(stringResource(R.string.dev_seed_demo)) },
                        supportingContent = { Text(stringResource(R.string.dev_seed_demo_desc), style = MaterialTheme.typography.bodySmall) },
                        trailingContent = { TextButton(onClick = viewModel::seedDemo, enabled = !state.busy) { Text(stringResource(R.string.dev_run)) } },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    ListItem(
                        leadingContent = { Icon(Icons.Outlined.DeleteSweep, null) },
                        headlineContent = { Text(stringResource(R.string.dev_clear_demo)) },
                        supportingContent = { Text(stringResource(R.string.dev_clear_demo_desc), style = MaterialTheme.typography.bodySmall) },
                        trailingContent = { TextButton(onClick = viewModel::clearDemo, enabled = !state.busy) { Text(stringResource(R.string.dev_run)) } },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
    }

    if (state.screenLockMissing) {
        AlertDialog(
            onDismissRequest = viewModel::dismissScreenLockMissing,
            title = { Text(stringResource(R.string.ui_lock)) },
            text = { DialogBody { Text(stringResource(R.string.ui_lock_needs_screen_lock)) } },
            confirmButton = { TextButton(onClick = { viewModel.dismissScreenLockMissing(); viewModel.openScreenLockSettings(context) }) { Text(stringResource(R.string.ob_access_button)) } },
            dismissButton = { TextButton(onClick = viewModel::dismissScreenLockMissing) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    state.retentionQuestion?.let { question ->
        AlertDialog(
            onDismissRequest = { viewModel.answerRetention(agreed = false) },
            title = { Text(pluralStringResource(R.plurals.retention_ask_title, question.copies, question.copies)) },
            text = { DialogBody { Text(pluralStringResource(R.plurals.retention_ask_body, question.days, question.days)) } },
            confirmButton = { TextButton(onClick = { viewModel.answerRetention(agreed = true) }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { viewModel.answerRetention(agreed = false) }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (mediaDisclosure) {
        AlertDialog(
            onDismissRequest = { mediaDisclosure = false },
            title = { Text(stringResource(R.string.media_disclosure_title)) },
            text = { DialogBody { Text(stringResource(R.string.media_disclosure_body)) } },
            confirmButton = { TextButton(onClick = { viewModel.acceptMediaDisclosure(); viewModel.setMediaCopy(true); mediaDisclosure = false }) { Text(stringResource(R.string.action_ok)) } },
            dismissButton = { TextButton(onClick = { mediaDisclosure = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (deleteDialog) {
        DeleteVaultDialog(
            title = stringResource(R.string.delete_everything_confirm_title),
            body = stringResource(R.string.delete_everything_desc),
            onDismiss = { deleteDialog = false },
            onDelete = {
                deleteDialog = false
                viewModel.deleteEverything(onDeletedEverything)
            },
        )
    }
    importDialog?.let { uri ->
        var key by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { importDialog = null },
            title = { Text(stringResource(R.string.backup_import)) },
            text = {
                DialogBody {
                    Text(stringResource(R.string.backup_import_key_prompt))
                    RecoveryKeyField(value = key, onValueChange = { key = it })
                }
            },
            confirmButton = { TextButton(onClick = { viewModel.import(uri, key); importDialog = null }, enabled = key.isNotBlank()) { Text(stringResource(R.string.action_restore)) } },
            dismissButton = { TextButton(onClick = { importDialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (timeDialog) {
        val picker = rememberTimePickerState(initialHour = s.reminderHour, initialMinute = s.reminderMinute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { timeDialog = false },
            text = { TimePicker(state = picker) },
            confirmButton = { TextButton(onClick = { viewModel.setReminderTime(picker.hour, picker.minute); timeDialog = false }) { Text(stringResource(R.string.action_ok)) } },
            dismissButton = { TextButton(onClick = { timeDialog = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (limitations) {
        AlertDialog(
            onDismissRequest = { limitations = false },
            title = { Text(stringResource(R.string.about_limitations)) },
            text = { DialogBody { Text(stringResource(R.string.about_limitations_body)) } },
            confirmButton = { TextButton(onClick = { limitations = false }) { Text(stringResource(R.string.action_close)) } },
        )
    }
    if (privacy) PrivacyPolicyDialog(onDismiss = { privacy = false })
    if (licenses) {
        AlertDialog(
            onDismissRequest = { licenses = false },
            title = { Text(stringResource(R.string.about_licenses)) },
            text = { DialogBody { Text(stringResource(R.string.about_licenses_body)) } },
            confirmButton = { TextButton(onClick = { licenses = false }) { Text(stringResource(R.string.action_close)) } },
        )
    }
}

/** The label follows the slider; [days] is what is set, and nothing changes before the slider is let go. */
@Composable
internal fun RetentionChoice(days: Int, settled: Int, outliving: Int, onChoose: (Int) -> Unit) {
    var chosen by remember(days, settled) { mutableStateOf(days) }
    val name = stringResource(R.string.section_retention)
    val label = pluralStringResource(R.plurals.retention_days, chosen, chosen)
    Text(label, style = MaterialTheme.typography.bodyLarge)
    Slider(
        value = chosen.toFloat(),
        onValueChange = { chosen = it.roundToInt() },
        onValueChangeFinished = { if (chosen != days) onChoose(chosen) },
        valueRange = 1f..365f,
        steps = 0,
        // Without these a screen reader says "8 per cent".
        modifier = Modifier.semantics {
            contentDescription = name
            stateDescription = label
        },
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (preset in listOf(7, 30, 90, 365)) {
            FilterChip(selected = days == preset, onClick = { if (preset != days) onChoose(preset) }, label = { Text(numberText(preset)) })
        }
    }
    if (outliving > 0) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(pluralStringResource(R.plurals.retention_outlive, outliving, outliving), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { onChoose(days) }) { Text(stringResource(R.string.retention_delete_now)) }
        }
    }
    Text(stringResource(R.string.retention_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun BackupRunning(onStop: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LoadingIndicator()
        TextButton(onClick = onStop) { Text(stringResource(R.string.backup_abort)) }
    }
}

@Composable
private fun ThemeChoice(current: ThemeMode, onChoose: (ThemeMode) -> Unit) {
    val modes = ThemeMode.entries
    val names = modes.map { stringResource(when (it) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark }) }
    val widest = names.maxOf { textWidth(it, MaterialTheme.typography.labelLarge) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (widest + SEGMENT_REST <= maxWidth / modes.size) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                modes.forEachIndexed { i, m ->
                    SegmentedButton(selected = current == m, onClick = { onChoose(m) }, shape = SegmentedButtonDefaults.itemShape(i, modes.size), label = { Text(names[i]) })
                }
            }
        } else {
            // Three equal parts would break a word; chips take the width they need.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                modes.forEachIndexed { i, m -> FilterChip(selected = current == m, onClick = { onChoose(m) }, label = { Text(names[i]) }) }
            }
        }
    }
}

/** What a segment needs beside its label: the padding on both sides, the check mark and the space after it. */
private val SEGMENT_REST = 50.dp

/**
 * A row with one button. A short label stands at the end of the row. A long one would leave the text
 * a column one word wide, so it goes underneath. [running] takes the place of the button.
 */
@Composable
private fun ActionItem(
    icon: ImageVector,
    title: String,
    action: String,
    onAction: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
    running: (@Composable () -> Unit)? = null,
    description: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val color = if (danger) MaterialTheme.colorScheme.error else Color.Unspecified
    val below = textWidth(action, MaterialTheme.typography.labelLarge) > LONGEST_ACTION_BESIDE
    val button: @Composable () -> Unit = running ?: { TextButton(onClick = onAction, enabled = enabled) { Text(action, color = color) } }
    ListItem(
        leadingContent = { Icon(icon, null, tint = if (danger) MaterialTheme.colorScheme.error else LocalContentColor.current) },
        headlineContent = { Text(title, color = color) },
        supportingContent = if (below || description != null) {
            {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    description?.invoke(this)
                    // The padding of a text button is inside it; the offset puts its label under the text.
                    if (below) Box(Modifier.offset(x = (-12).dp)) { button() }
                }
            }
        } else {
            null
        },
        trailingContent = button.takeUnless { below },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

private val LONGEST_ACTION_BESIDE = 72.dp

@Composable
private fun ToggleRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit, warning: String? = null) {
    ListItem(
        // The whole row is the control: a larger target, and a screen reader says the name with the state.
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        headlineContent = { Text(title) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(description, style = MaterialTheme.typography.bodySmall)
                if (warning != null) Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun demoResultText(result: DemoResult?): String? = when (result) {
    null -> null
    is DemoResult.Seeded -> stringResource(R.string.dev_result_seeded, result.conversations, result.messages)
    DemoResult.Cleared -> stringResource(R.string.dev_result_cleared)
    is DemoResult.Failed -> stringResource(R.string.dev_result_failed, result.reason)
}
