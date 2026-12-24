package dev.quietinbox.feature.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import dev.quietinbox.core.designsystem.R as Shared

/**
 * NOTICE as the app shows it. The file is wrapped for a terminal, which would break every line twice on
 * a phone: lines are joined to paragraphs and points, and no word is changed.
 */
internal fun noticeLines(text: String): List<PolicyLine> = buildList {
    for (block in text.split(Regex("\\n\\s*\\n"))) {
        val lines = block.lines().map(String::trim).filter(String::isNotEmpty)
        if (lines.size == 1 && lines[0].none(Char::isLowerCase)) {
            add(PolicyLine(PolicyLine.Kind.HEADING, lines[0]))
            continue
        }
        var open: PolicyLine? = null
        for (line in lines) {
            val point = line.startsWith("- ") || line.startsWith("* ")
            if (point) {
                open?.let(::add)
                open = PolicyLine(PolicyLine.Kind.ITEM, line.drop(2))
            } else {
                open = open?.let { it.copy(text = it.text + " " + line) } ?: PolicyLine(PolicyLine.Kind.PARAGRAPH, line)
            }
        }
        open?.let(::add)
    }
}

/** The licence of the app, and what the licences of its libraries want in every copy: their names and texts. */
@Composable
internal fun LicencesDialog(onDismiss: () -> Unit) {
    val resources = LocalResources.current
    val lines = remember(resources) { noticeLines(resources.openRawResource(R.raw.notice).bufferedReader().use { it.readText() }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Shared.string.about_licenses)) },
        text = { PolicyText(lines, intro = stringResource(Shared.string.about_licenses_body)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Shared.string.action_close)) } },
    )
}
