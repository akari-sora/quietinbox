package dev.quietinbox.feature.inbox

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** What the inbox says when it has nothing to list, and when it cannot know what there is. */
class InboxListTest {
    @get:Rule
    val rule = createComposeRule()

    private val res = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private fun show(state: InboxUiState) = rule.setContent {
        QuietInboxTheme {
            Column {
                Text(summaryLine(state))
                InboxList(state, PaddingValues(), {}, {}, {}, {}, {}, {}, {}, {}, {}, { true }, {})
            }
        }
    }

    private fun count(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().size

    @Test
    fun aVaultThatDoesNotOpenIsNotCalledEmpty(): Unit {
        show(InboxUiState(loading = false, vaultLocked = true, listenerGranted = true))
        rule.onNodeWithText(res.getString(R.string.inbox_banner_locked)).assertIsDisplayed()
        rule.onNodeWithText(res.getString(R.string.vault_locked_title)).assertIsDisplayed()
        assertEquals(0, count(res.getString(R.string.inbox_empty_title)))
        assertEquals(0, count(res.getQuantityString(R.plurals.inbox_summary_saved, 0, 0)))
        assertEquals(0, count(res.getString(R.string.inbox_send_test)))
    }

    /** Seen after a restart of the phone: for as long as a full vault took to open, the title said that nothing is saved. */
    @Test
    fun aVaultThatIsStillOpeningIsNotCalledEmpty(): Unit {
        rule.setContent { QuietInboxTheme { Text(summaryLine(InboxUiState())) } }
        assertEquals(0, count(res.getQuantityString(R.plurals.inbox_summary_saved, 0, 0)))
    }

    @Test
    fun anOpenVaultWithoutCopiesIsCalledEmpty(): Unit {
        show(InboxUiState(loading = false, listenerGranted = true, activeSources = 1))
        rule.onNodeWithText(res.getString(R.string.inbox_empty_title)).assertIsDisplayed()
        rule.onNodeWithText(res.getQuantityString(R.plurals.inbox_summary_saved, 0, 0)).assertIsDisplayed()
    }
}
