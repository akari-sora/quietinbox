package dev.quietinbox.feature.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The policy is there in English and Chinese only. In the Arabic app it was laid out from right to
 * left: every full stop stood at the beginning of its line, and "1." behind its heading.
 * The text is tested without its dialog: the APK of these tests does not declare `supportsRtl`, so a
 * window of its own is always laid out from left to right.
 */
class PrivacyPolicyDirectionTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theEnglishPolicyReadsFromLeftToRightInTheArabicApp() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val lines = policyLines(resources.openRawResource(R.raw.privacy).bufferedReader().use { it.readText() })
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                QuietInboxTheme { PolicyText(lines) }
            }
        }
        val text = rule.onNode(hasText(lines.first { it.kind == PolicyLine.Kind.ITEM }.text))
        val point = rule.onAllNodes(hasText("•"))[0]
        assertEquals(LayoutDirection.Ltr, text.fetchSemanticsNode().layoutInfo.layoutDirection)
        assertTrue("the point of a list stands before its text", point.getBoundsInRoot().left < text.getBoundsInRoot().left)
    }
}
