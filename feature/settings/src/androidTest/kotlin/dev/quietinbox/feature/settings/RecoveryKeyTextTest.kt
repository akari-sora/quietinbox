package dev.quietinbox.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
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
    fun whatIsReadFromTheScreenInArabicOpensTheBackup(): Unit {
        show(LayoutDirection.Rtl)
        for (bytes in KEYS) {
            rule.runOnIdle { key = RecoveryKeyCodec.encode(bytes) }
            for (tag in listOf(SHOWN, TYPED)) {
                val copied = readFromLeftToRight(tag)
                assertEquals("$tag: the groups change places", key, copied)
                assertArrayEquals(bytes, RecoveryKeyCodec.decode(copied))
            }
        }
    }

    private fun show(direction: LayoutDirection) = rule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            QuietInboxTheme {
                // A narrow phone: the key takes several lines.
                Column(Modifier.width(280.dp)) {
                    RecoveryKeyText(key, Modifier.testTag(SHOWN))
                    RecoveryKeyField(key, {}, Modifier.testTag(TYPED))
                }
            }
        }
    }

    /** The characters of every line in the order of their places on the screen. */
    private fun readFromLeftToRight(tag: String): String {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        val text = layout.layoutInput.text.text
        return (0 until layout.lineCount).joinToString("") { line ->
            (layout.getLineStart(line) until layout.getLineEnd(line)).sortedBy { layout.getBoundingBox(it).left }.map { text[it] }.joinToString("")
        }
    }

    private companion object {
        const val SHOWN = "shown"
        const val TYPED = "typed"

        /** About one random key in 150 starts with four digits and goes on with a letter; these all do, and some do not. */
        val KEYS: List<ByteArray> = Random(1_224).let { random ->
            fun next() = ByteArray(RecoveryKeyCodec.KEY_BYTES).also(random::nextBytes)
            fun changesPlaces(bytes: ByteArray) = RecoveryKeyCodec.encode(bytes).let { it.take(4).all(Char::isDigit) && it[5].isLetter() }
            generateSequence(::next).filter(::changesPlaces).take(40).toList() + List(160) { next() }
        }
    }
}
