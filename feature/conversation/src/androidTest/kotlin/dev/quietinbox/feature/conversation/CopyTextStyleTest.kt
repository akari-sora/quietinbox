package dev.quietinbox.feature.conversation

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.Density
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import dev.quietinbox.core.designsystem.theme.asWritten
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Large text divides a long word of ours with a hyphen. The text of a copy never gets one: the
 * reader could not tell it from one that the sender wrote.
 */
class CopyTextStyleTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun largeTextDividesOurWordsAndNeverTheWordsOfACopy(): Unit {
        show(fontScale = 1.3f)

        assertEquals(Hyphens.Auto, styleOf(OURS).hyphens)
        assertEquals(Hyphens.None, styleOf(COPY).hyphens)
    }

    @Test
    fun textOfTheUsualSizeIsNotDivided(): Unit {
        show(fontScale = 1f)

        assertEquals(Hyphens.None, styleOf(OURS).hyphens)
    }

    /** Below Android 13 the default locale stays the device's; text would be laid out for the wrong language. */
    @Test
    fun textIsLaidOutForTheLanguageOfTheAppAndNotOfTheDevice(): Unit {
        show(fontScale = 1f, language = "ja")

        assertEquals("ja", styleOf(OURS).localeList?.first()?.language)
    }

    private fun show(fontScale: Float, language: String = "de") = rule.setContent {
        val configuration = Configuration(LocalConfiguration.current).apply { setLocales(LocaleList.forLanguageTags(language)) }
        CompositionLocalProvider(
            LocalConfiguration provides configuration,
            LocalDensity provides Density(LocalDensity.current.density, fontScale),
        ) { QuietInboxTheme { Both() } }
    }

    @Composable
    private fun Both() = Column {
        Text(OURS)
        Text(COPY, style = MaterialTheme.typography.bodyLarge.asWritten())
    }

    private fun styleOf(text: String): TextStyle {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single().layoutInput.style
    }

    private companion object {
        const val OURS = "Wiederherstellungsschlüssel"
        const val COPY = "Donaudampfschifffahrtsgesellschaft"
    }
}
