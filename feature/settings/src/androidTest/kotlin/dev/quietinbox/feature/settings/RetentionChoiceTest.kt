package dev.quietinbox.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

/** The words of the English catalogue; the tests of this module run in English. */
class RetentionChoiceTest {
    @get:Rule
    val rule = createComposeRule()

    private var days by mutableIntStateOf(30)
    private var settled by mutableIntStateOf(0)
    private var outliving by mutableIntStateOf(0)
    private val chosen = ArrayList<Int>()

    private fun show() = rule.setContent { QuietInboxTheme { Column { RetentionChoice(days, settled, outliving) { chosen += it } } } }

    private val slider get() = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
    private fun spoken() = slider.fetchSemanticsNode().config.let { it.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() to it.getOrNull(SemanticsProperties.StateDescription) }

    @Test
    fun theLabelFollowsTheFingerAndNothingIsSetBeforeItIsLifted() {
        show()
        rule.onNodeWithText("Keep copies for 30 days").assertExists()
        // Several moves, as a finger makes them: the first only tells a drag from a tap.
        slider.performTouchInput {
            down(centerLeft)
            repeat(10) { moveBy(Offset(width / 20f, 0f)) }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Keep copies for 30 days").assertDoesNotExist()
        assertEquals(emptyList<Int>(), chosen)
        slider.performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(1, chosen.size)
        rule.onNodeWithText("Keep copies for ${chosen.single()} days").assertExists()
        // The question was answered with no: the slider shows again what is set.
        rule.runOnIdle { settled++ }
        rule.onNodeWithText("Keep copies for 30 days").assertExists()
    }

    @Test
    fun aScreenReaderHearsWhatTheSliderIsAndItsDays() {
        show()
        assertEquals("How long copies are kept" to "Keep copies for 30 days", spoken())
        slider.fetchSemanticsNode().config[SemanticsActions.SetProgress].action!!.let { act -> rule.runOnIdle { act(90f) } }
        rule.waitForIdle()
        assertNotEquals("Keep copies for 30 days", spoken().second)
    }

    @Test
    fun copiesThatOutliveThePeriodAreCountedWithAWayToDeleteThem() {
        show()
        rule.onNodeWithText("Delete now").assertDoesNotExist()
        rule.runOnIdle { outliving = 12 }
        rule.onNodeWithText("12 saved copies are older than this.").assertExists()
        rule.onNodeWithText("Delete now").performClick()
        assertEquals(listOf(30), chosen)
    }
}
