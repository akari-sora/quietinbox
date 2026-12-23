package dev.quietinbox.platform.storage.repo

import dev.quietinbox.core.parser.TextHeuristics
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.util.Locale

class DemoWordsTest : FunSpec({
    test("every language has one line for every demo text, and no Chinese is left in it") {
        val keys = DemoLocalisation.forLocale(Locale.JAPANESE).keys
        val han = Regex("""\p{IsHan}""")
        DemoWords.BY_LANGUAGE.keys.forEach { language ->
            withClue(language) {
                DemoWords.BY_LANGUAGE.getValue(language).trimIndent().lines().size shouldBe keys.size - DemoWords.RECENT_KEYS.size
                val words = DemoLocalisation.forLocale(Locale.forLanguageTag(language))
                // Five of the messages are written in English and need no English words.
                words.keys shouldBe if (language == "en") keys - DemoWords.RECENT_KEYS.toSet() else keys
                words.values.filter { it.isBlank() || han.containsMatchIn(it) }.shouldBeEmpty()
                // The one line the parser has to know: a shifted list would show here.
                TextHeuristics.isPreviewPlaceholder(words.getValue("您有一則新訊息 You have a new message")) shouldBe true
            }
        }
    }

    test("the English messages of the store pictures are translated for every language but English and Chinese") {
        DemoWords.RECENT.keys shouldBe DemoWords.BY_LANGUAGE.keys - "en" + setOf("ja", "ko")
        DemoWords.RECENT.forEach { (language, lines) ->
            withClue(language) { lines.trimIndent().lines().count { it.isNotBlank() } shouldBe DemoWords.RECENT_KEYS.size }
        }
    }
})
