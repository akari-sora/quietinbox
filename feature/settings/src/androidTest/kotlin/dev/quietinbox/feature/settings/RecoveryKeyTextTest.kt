package dev.quietinbox.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import dev.quietinbox.platform.crypto.RecoveryKeyCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Random

/**
 * A person copies the key from the screen by hand, from left to right and line by line. What they
 * write down has to be the key, also where the rest of the app reads from right to left.
 */
class RecoveryKeyTextTest {

    @get:Rule
    val rule = createComposeRule()

    private var key by mutableStateOf("")

    @Test
    fun theKeyInAnArabicFieldReadsAsItWasTyped(): Unit {
        rule.setContent { InArabic { RecoveryKeyField(key, {}, Modifier.testTag(TYPED)) } }
        for (bytes in KEYS) {
            rule.runOnIdle { key = RecoveryKeyCodec.encode(bytes) }
            val copied = readFromLeftToRight(TYPED)
            assertEquals("the groups change places", key, copied)
            assertArrayEquals(bytes, RecoveryKeyCodec.decode(copied))
        }
    }

    /**
     * Compared as pictures: the layout a plain Text hands to a test is made anew for the question
     * and is not the one on the screen, which it called right while the first group stood at the end.
     */
    @Test
    fun theKeyShownInArabicLooksExactlyAsInEnglish(): Unit {
        rule.setContent {
            Column {
                InArabic { RecoveryKeyText(key, Modifier.testTag(SHOWN)) }
                Box(Modifier.width(280.dp)) { QuietInboxTheme { RecoveryKeyText(key, Modifier.testTag(ENGLISH)) } }
            }
        }
        for (bytes in KEYS) {
            rule.runOnIdle { key = RecoveryKeyCodec.encode(bytes) }
            val arabic = rule.onNodeWithTag(SHOWN).captureToImage().asAndroidBitmap()
            val english = rule.onNodeWithTag(ENGLISH).captureToImage().asAndroidBitmap()
            assertTrue("$key is drawn in another order in Arabic", arabic.sameAs(english))
        }
    }

    @Test
    fun noGroupOfTheShownKeyIsSplitBetweenTwoLines(): Unit {
        key = RecoveryKeyCodec.encode(KEYS.first())
        rule.setContent { InArabic { RecoveryKeyText(key, Modifier.testTag(SHOWN)) } }
        val layout = layoutOf(SHOWN)
        val lines = (0 until layout.lineCount).map { layout.layoutInput.text.text.substring(layout.getLineStart(it), layout.getLineEnd(it)).replace("\u200B", "") }
        assertTrue("the key takes several lines", lines.size > 1)
        assertEquals(key, lines.joinToString(""))
        for (line in lines) assertTrue(line, line.trim('-').split('-').all { it.length == 4 })
    }

    /** A narrow phone: the key takes several lines. */
    @Composable
    private fun InArabic(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        QuietInboxTheme { Box(Modifier.width(280.dp)) { content() } }
    }

    private fun layoutOf(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    /** The characters of every line in the order of their places on the screen. */
    private fun readFromLeftToRight(tag: String): String {
        val layout = layoutOf(tag)
        val text = layout.layoutInput.text.text
        return (0 until layout.lineCount).joinToString("") { line ->
            (layout.getLineStart(line) until layout.getLineEnd(line)).sortedBy { layout.getBoundingBox(it).left }.map { text[it] }.joinToString("")
        }
    }

    private companion object {
        const val SHOWN = "shown"
        const val TYPED = "typed"
        const val ENGLISH = "english"

        /** About one random key in 150 starts with four digits and goes on with a letter; these all do, and some do not. */
        val KEYS: List<ByteArray> = Random(1_224).let { random ->
            fun next() = ByteArray(RecoveryKeyCodec.KEY_BYTES).also(random::nextBytes)
            fun changesPlaces(bytes: ByteArray) = RecoveryKeyCodec.encode(bytes).let { it.take(4).all(Char::isDigit) && it[5].isLetter() }
            generateSequence(::next).filter(::changesPlaces).take(40).toList() + List(160) { next() }
        }
    }
}
