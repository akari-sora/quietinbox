package dev.quietinbox.feature.health

import android.text.format.Formatter
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.components.DeleteVaultDialog
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import dev.quietinbox.platform.storage.db.VaultProblem
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/** A full disk used to be called a broken key, next to a button that deletes the vault. */
class VaultLockedCardTest {

    @get:Rule
    val rule = createComposeRule()

    private val res = InstrumentationRegistry.getInstrumentation().targetContext
    private fun key(reason: Int) = res.getString(R.string.vault_locked_body, res.getString(reason))
    private val texts = mapOf(
        VaultProblem.KEY_INVALID to key(R.string.vault_failure_invalidated),
        VaultProblem.KEY_UNREADABLE to key(R.string.vault_failure_tampered),
        VaultProblem.KEY_STORE_UNAVAILABLE to key(R.string.vault_failure_unavailable),
        VaultProblem.NOT_OPENED to res.getString(R.string.vault_not_opened),
        VaultProblem.NOT_A_DATABASE to res.getString(R.string.vault_not_a_database),
    )

    private fun shows(problem: VaultProblem) {
        rule.setContent { QuietInboxTheme { VaultLockedCard(problem, freeBytes = 3_000_000, onRetry = {}, onStartOver = {}) } }
        for ((other, text) in texts) rule.onAllNodesWithText(text).assertCountEquals(if (other == problem) 1 else 0)
        rule.onNodeWithText(res.getString(R.string.vault_locked_retry)).assertIsDisplayed()
        val free = res.getString(R.string.vault_free_space, Formatter.formatShortFileSize(res, 3_000_000))
        rule.onAllNodesWithText(free).assertCountEquals(if (problem == VaultProblem.NOT_OPENED) 1 else 0)
    }

    @Test fun aKeyThatIsNoLongerValid() = shows(VaultProblem.KEY_INVALID)

    @Test fun aKeyFileThatCannotBeRead() = shows(VaultProblem.KEY_UNREADABLE)

    @Test fun aKeyStoreThatDoesNotAnswer() = shows(VaultProblem.KEY_STORE_UNAVAILABLE)

    @Test fun aVaultThatDidNotOpenShowsTheFreeSpaceInsteadOfBlamingTheKey() = shows(VaultProblem.NOT_OPENED)

    @Test fun aFileThatDoesNotFitTheKey() = shows(VaultProblem.NOT_A_DATABASE)

    @Test
    fun theVaultIsDeletedOnlyAfterTheWordIsTyped() {
        var deleted = 0
        rule.setContent { QuietInboxTheme { DeleteVaultDialog("title", "body", onDismiss = {}, onDelete = { deleted++ }) } }
        val button = rule.onNodeWithText(res.getString(R.string.action_delete))
        button.assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("delete")
        button.assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextReplacement("DELETE")
        button.assertIsEnabled()
        button.performClick()
        rule.runOnIdle { deleted shouldBe 1 }
    }
}
