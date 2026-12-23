package dev.quietinbox.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.platform.storage.settings.AppLanguage

/** Every language under its own name, so that someone in the wrong one can find the way out. */
@Composable
internal fun LanguageDialog(current: AppLanguage.Choice?, onDismiss: () -> Unit, onChoose: (AppLanguage.Choice?) -> Unit) {
    val choices = listOf(null) + AppLanguage.CHOICES
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (choices.indexOf(current) - 2).coerceAtLeast(0))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.language_title)) },
        text = {
            Box {
                LazyColumn(state = list, modifier = Modifier.selectableGroup()) {
                    items(choices, key = { it?.tag ?: "" }) { choice ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(selected = choice == current, role = Role.RadioButton, onClick = { onChoose(choice) }),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = choice == current, onClick = null)
                            Text(
                                choice?.name ?: stringResource(R.string.language_system),
                                // The tag makes a screen reader say the name in its own language, and
                                // picks the right shapes for characters that Chinese and Japanese share.
                                style = MaterialTheme.typography.bodyLarge.copy(localeList = choice?.let { LocaleList(it.tag) }),
                            )
                        }
                    }
                }
                // The list can end exactly between two rows, and then nothing says that there is more.
                if (list.canScrollBackward) HorizontalDivider(Modifier.align(Alignment.TopCenter))
                if (list.canScrollForward) HorizontalDivider(Modifier.align(Alignment.BottomCenter))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
