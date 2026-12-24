package dev.quietinbox.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.quietinbox.core.designsystem.R

/** What has to be typed before everything is deleted. The same in every language, as the texts say. */
private const val TYPED_TO_DELETE = "DELETE"

/** Asks before the whole vault is deleted; the button works only once the word is typed. */
@Composable
fun DeleteVaultDialog(title: String, body: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            DialogBody {
                Text(body)
                Text(stringResource(R.string.delete_everything_confirm_body))
                OutlinedTextField(value = typed, onValueChange = { typed = it }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = onDelete, enabled = typed == TYPED_TO_DELETE) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/**
 * The body of a dialog. It scrolls, because an AlertDialog cuts off what is taller than the screen,
 * and with the largest text a question about deleting is.
 */
@Composable
fun DialogBody(content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box {
        Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        // The screen can end between two paragraphs, and then nothing else says that there is more.
        if (scroll.canScrollBackward) HorizontalDivider(Modifier.align(Alignment.TopCenter))
        if (scroll.canScrollForward) HorizontalDivider(Modifier.align(Alignment.BottomCenter))
    }
}
