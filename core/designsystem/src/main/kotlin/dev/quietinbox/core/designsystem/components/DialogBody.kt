package dev.quietinbox.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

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
