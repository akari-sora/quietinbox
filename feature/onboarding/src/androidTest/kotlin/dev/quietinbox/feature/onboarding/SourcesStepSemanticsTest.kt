package dev.quietinbox.feature.onboarding

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import dev.quietinbox.core.model.SourceVerificationTier
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Rendered Compose semantics test for Onboarding SourcesStep:
 * Verifies that sources render honest tier badges (e.g. SYNTHETIC_ONLY for WhatsApp)
 * and never claim REAL_DEVICE_PASSED based solely on adapter presence.
 */
class SourcesStepSemanticsTest {

    @get:Rule
    val rule = createComposeRule()

    private val res = InstrumentationRegistry.getInstrumentation().targetContext
    private val verifiedLabel = res.getString(R.string.source_tier_verified)
    private val syntheticOnlyLabel = res.getString(R.string.source_tier_synthetic_only)
    private val untestedLabel = res.getString(R.string.source_tier_untested)

    @Test
    fun sourcesStepRendersHonestTierPerChoice(): Unit {
        val choices = listOf(
            SourceChoice(
                packageName = "com.whatsapp",
                label = "WhatsApp",
                installed = true,
                hasAdapter = true,
            ),
            SourceChoice(
                packageName = "dev.quietinbox.app.debug",
                label = "Synthetic Publisher",
                installed = true,
                hasAdapter = true,
                tier = SourceVerificationTier.REAL_DEVICE_PASSED,
            ),
            SourceChoice(
                packageName = "com.custom.app",
                label = "Custom App",
                installed = true,
                hasAdapter = false,
            ),
        )

        val state = OnboardingUiState(
            step = 1,
            choices = choices,
        )

        rule.setContent {
            QuietInboxTheme {
                SourcesStep(state = state, onToggle = {})
            }
        }

        // WhatsApp has synthetic only label, NOT verified
        rule.onAllNodes(hasText(syntheticOnlyLabel)).assertCountEquals(1)
        // Synthetic publisher has verified label
        rule.onAllNodes(hasText(verifiedLabel)).assertCountEquals(1)
        // Custom app has untested label
        rule.onAllNodes(hasText(untestedLabel)).assertCountEquals(1)
    }

    @Test
    fun aRowIsOneControlThatSaysItsNameOnceAndAnAppThatIsNotThereCannotBeChosen(): Unit {
        val toggled = mutableListOf<String>()
        val choices = listOf(
            SourceChoice(packageName = "com.whatsapp", label = "WhatsApp", installed = true, hasAdapter = true),
            SourceChoice(packageName = "org.telegram.messenger", label = "Telegram", installed = false, hasAdapter = true),
        )
        rule.setContent {
            QuietInboxTheme {
                SourcesStep(state = OnboardingUiState(step = 1, choices = choices), onToggle = { toggled += it })
            }
        }

        rule.onNodeWithText("WhatsApp").assertIsToggleable().assertIsOff().performClick()
        assertEquals(listOf("com.whatsapp"), toggled)
        rule.onNodeWithText("Telegram").assertIsNotEnabled()
        // Neither the badge's letters nor a second copy of the name is read out.
        rule.onAllNodes(hasText("WH")).assertCountEquals(0)
        rule.onAllNodes(hasContentDescription("WhatsApp")).assertCountEquals(0)
    }
}
