package dev.quietinbox.feature.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The three buttons under a failed test: a long label must not squeeze the button after it. */
class StepButtonsTest {

    @get:Rule
    val rule = createComposeRule()

    private val res = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun aLongLabelLeavesTheOtherButtonsWholeOnANarrowPhoneWithLargeText(): Unit {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.3f)) {
                QuietInboxTheme {
                    Box(Modifier.width(360.dp)) {
                        StepButtons(OnboardingUiState(step = 3, testSent = true, testTimedOut = true), onBack = {}, onNext = {}, onSkip = {})
                    }
                }
            }
        }

        for (label in listOf(R.string.ob_back, R.string.ob_skip_unverified, R.string.ob_next)) {
            assertEquals(res.getString(label), 1, linesOf(res.getString(label)))
        }
    }

    private fun linesOf(text: String): Int {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single().lineCount
    }
}
