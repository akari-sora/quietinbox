package dev.quietinbox.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.quietinbox.core.designsystem.R
import java.time.LocalDate

/**
 * Asks for the format and says plainly that the file is not encrypted; [onHtml] and [onCsv] then
 * get a file name and let the user pick a place. Returns what the export button calls.
 */
@Composable
fun rememberReadableExport(onHtml: (fileName: String) -> Unit, onCsv: (fileName: String) -> Unit): () -> Unit {
    var dialog by rememberSaveable { mutableStateOf(false) }
    var html by rememberSaveable { mutableStateOf(true) }
    if (dialog) {
        AlertDialog(
            onDismissRequest = { dialog = false },
            icon = { Icon(Icons.Outlined.LockOpen, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.readable_export_warn_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.readable_export_warn_body))
                    Text(stringResource(R.string.readable_export_no_images))
                    Column(Modifier.selectableGroup()) {
                        FormatRow(stringResource(R.string.readable_export_html), html) { html = true }
                        FormatRow(stringResource(R.string.readable_export_csv), !html) { html = false }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = false
                    val name = "quietinbox-${LocalDate.now()}"
                    if (html) onHtml("$name.html") else onCsv("$name.csv")
                }) { Text(stringResource(R.string.readable_export_confirm)) }
            },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    return { dialog = true }
}

/** How an export ended: [messages] written, or null when the file is incomplete. */
@Composable
fun readableExportText(messages: Int?): String =
    if (messages == null) stringResource(R.string.readable_export_failed) else pluralStringResource(R.plurals.readable_export_done, messages, messages)

@Composable
private fun FormatRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
