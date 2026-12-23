package dev.quietinbox.feature.conversation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/** The bar of a 360dp phone leaves 190dp between its buttons. The largest text cut a name to "Mia Lest…". */
class ConversationTitleTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theLargestTextShowsTheWholeName(): Unit {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                QuietInboxTheme {
                    Box(Modifier.width(190.dp)) { ConversationTitle(title = NAME, source = "App: Chat", identityKey = "key") }
                }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(NAME).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("the name is cut short", layouts.single().isLineEllipsized(0))
    }

    private companion object {
        const val NAME = "Nguyễn Minh Anh"
    }
}
