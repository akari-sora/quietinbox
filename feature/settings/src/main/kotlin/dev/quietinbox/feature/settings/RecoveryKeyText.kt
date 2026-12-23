package dev.quietinbox.feature.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextDirection

/**
 * The recovery key reads from left to right in every language. In a right-to-left paragraph a first
 * group of digits moves behind the group after it, and somebody who writes down what the screen
 * shows then holds a key that opens nothing.
 */
@Composable
private fun recoveryKeyStyle(): TextStyle = MaterialTheme.typography.bodyMedium.copy(
    fontFamily = FontFamily.Monospace,
    textDirection = TextDirection.Ltr,
    hyphens = Hyphens.None,
)

/** A line ends between two groups, never inside one, so that the key can be copied group by group. */
@Composable
internal fun RecoveryKeyText(key: String, modifier: Modifier = Modifier) {
    Text(key.replace("-", "-\u200B"), modifier = modifier, style = recoveryKeyStyle())
}

@Composable
internal fun RecoveryKeyField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(value = value, onValueChange = onValueChange, modifier = modifier, minLines = 3, textStyle = recoveryKeyStyle())
}
