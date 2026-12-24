package dev.quietinbox.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.quietinbox.core.designsystem.components.DialogBody
import dev.quietinbox.core.designsystem.R as Shared

/** One line of `res/raw/privacy.md`, which uses a title, headings, paragraphs and lists only (`tools/release-texts.py`). */
internal data class PolicyLine(val kind: Kind, val text: String) {
    enum class Kind { TITLE, HEADING, PARAGRAPH, ITEM }
}

internal fun policyLines(text: String): List<PolicyLine> = text.lineSequence().map(String::trim).filter(String::isNotEmpty).map { line ->
    when {
        line.startsWith("# ") -> PolicyLine(PolicyLine.Kind.TITLE, line.removePrefix("# "))
        line.startsWith("## ") -> PolicyLine(PolicyLine.Kind.HEADING, line.removePrefix("## "))
        line.startsWith("- ") -> PolicyLine(PolicyLine.Kind.ITEM, line.removePrefix("- "))
        else -> PolicyLine(PolicyLine.Kind.PARAGRAPH, line)
    }
}.toList()

/**
 * The privacy policy, from a file in the app: it has to open without a network, which this app has
 * not got. It exists in English and Traditional Chinese; every other language shows the English one.
 */
@Composable
internal fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    val resources = LocalResources.current
    val lines = remember(resources) { policyLines(resources.openRawResource(R.raw.privacy).bufferedReader().use { it.readText() }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Shared.string.about_privacy)) },
        text = { PolicyText(lines) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Shared.string.action_close)) } },
    )
}

/**
 * Both languages of the policy, and the notices of the libraries, read from left to right, also in an
 * app that is set to Arabic. [intro] stands above them, in the language and direction of the app.
 */
@Composable
internal fun PolicyText(lines: List<PolicyLine>, intro: String? = null) {
    val ofTheApp = LocalLayoutDirection.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        SelectionContainer {
            DialogBody {
                if (intro != null) {
                    CompositionLocalProvider(LocalLayoutDirection provides ofTheApp) { Text(intro, modifier = Modifier.fillMaxWidth()) }
                }
                for (line in lines) {
                    when (line.kind) {
                        PolicyLine.Kind.TITLE -> Unit
                        PolicyLine.Kind.HEADING -> Text(line.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                        PolicyLine.Kind.PARAGRAPH -> Text(line.text)
                        PolicyLine.Kind.ITEM -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("•")
                            Text(line.text)
                        }
                    }
                }
            }
        }
    }
}
