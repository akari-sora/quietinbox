package dev.quietinbox.core.model

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe

class SearchNormalizerTest : FunSpec({
    test("normalises width, case and whitespace but keeps emoji") {
        SearchNormalizer.normalize("Ｈello   World 😀") shouldBe "hello world 😀"
    }

    test("CJK bigrams and Latin trigrams are produced") {
        val tokens = SearchNormalizer.tokens(SearchNormalizer.normalize("明天開會 hello"))
        tokens shouldContainAll setOf("明天", "天開", "開會", "hello", "hel", "ell", "llo")
    }

    test("an emoji-only query yields no tokens, which is the limit the empty-search hint states") {
        // Emoji survive normalisation (above) but neither tokeniser emits them, so an emoji-only
        // body is never indexed and an emoji-only query finds nothing (audit-2 S3): stated, not fixed.
        SearchNormalizer.tokens(SearchNormalizer.normalize("😀🎉")).toList() shouldBe emptyList()
    }

    test("single CJK character is indexed on its own") {
        SearchNormalizer.tokens("好") shouldContain "好"
        SearchNormalizer.tokens("明天開會") shouldContain "開"
    }

    test("query tokens are always a subset of the index tokens of a matching body") {
        val index = SearchNormalizer.tokens(SearchNormalizer.normalize("Hello meeting 明天開會"))
        for (q in listOf("hell", "meet", "eeting", "開", "開會", "hello")) {
            val qt = SearchNormalizer.queryTokens(SearchNormalizer.normalize(q))
            (qt - index).isEmpty() shouldBe true
        }
    }

    /** The old tokeniser broke a word at every vowel sign, so a query never met the index. */
    test("a word written with vowel signs is found by a part of it") {
        val bodies = listOf(
            "วันนี้ประชุมกี่โมง" to listOf("ประชุม", "วันนี้", "กี่โมง"),
            "आज मीटिंग कितने बजे है" to listOf("मीटिंग", "कितने", "मीटि"),
            "الاجتماع غدًا في المكتب" to listOf("الاجتماع", "غدا", "المكتب"),
            "Встреча ещё в силе" to listOf("встреча", "еще", "стреч"),
            "Rapat besok jam sembilan" to listOf("rapat", "besok", "bilan"),
        )
        for ((body, queries) in bodies) {
            val normalized = SearchNormalizer.normalize(body)
            val index = SearchNormalizer.tokens(normalized)
            for (q in queries) {
                val query = SearchNormalizer.normalize(q)
                val tokens = SearchNormalizer.queryTokens(query)
                withClue("$q in $body") {
                    tokens.isEmpty() shouldBe false
                    (tokens - index) shouldBe emptySet()
                    normalized.contains(query) shouldBe true
                }
            }
        }
    }

    test("accents, Arabic vowel signs and digit shapes make no difference") {
        SearchNormalizer.normalize("Xin chào, hẹn gặp ở Đà Nẵng") shouldBe "xin chao, hen gap o da nang"
        SearchNormalizer.normalize("mañana à Noël über Größe") shouldBe "manana a noel uber grosse"
        SearchNormalizer.normalize("مُحَمَّد") shouldBe SearchNormalizer.normalize("محمد")
        SearchNormalizer.normalize("أحمد إلى آخر") shouldBe SearchNormalizer.normalize("احمد الي اخر")
        SearchNormalizer.normalize("الساعة ٩") shouldBe SearchNormalizer.normalize("الساعه 9")
        // Kana and Hangul are composed again: the voiced sound mark is not an accent.
        SearchNormalizer.normalize("がんばって 회의") shouldBe "がんばって 회의"
    }

    test("a word with an apostrophe is found whichever apostrophe either side was typed with") {
        SearchNormalizer.normalize("On se voit aujourd’hui ? D’accord") shouldBe "on se voit aujourd'hui ? d'accord"
        SearchNormalizer.normalize("don‘t") shouldBe "don't"
        SearchNormalizer.findRange("On se voit aujourd’hui", SearchNormalizer.normalize("aujourd'hui")) shouldBe (11 until 22)
        SearchNormalizer.findRange("d'accord", SearchNormalizer.normalize("d’accord")) shouldBe (0 until 8)
        // It splits words, so the stored tokens are the same for both.
        SearchNormalizer.tokens(SearchNormalizer.normalize("d’accord")) shouldBe SearchNormalizer.tokens(SearchNormalizer.normalize("d'accord"))
    }

    test("a French ligature is found when it is typed as two letters, and the other way round") {
        SearchNormalizer.normalize("J’ai mal au cœur, ma sœur. Œuvre, curriculum vitæ") shouldBe "j'ai mal au coeur, ma soeur. oeuvre, curriculum vitae"
        "ma sœur".let { it.substring(SearchNormalizer.findRange(it, SearchNormalizer.normalize("soeur"))!!) } shouldBe "sœur"
    }

    test("Russian й is a letter, ё is е with dots") {
        SearchNormalizer.normalize("Мой") shouldBe "мой"
        SearchNormalizer.normalize("МОИ\u0306") shouldBe "мой"
        SearchNormalizer.normalize("Мои ключи") shouldBe "мои ключи"
        SearchNormalizer.findRange("Мои ключи", SearchNormalizer.normalize("мой")) shouldBe null
        SearchNormalizer.findRange("Мой дом", SearchNormalizer.normalize("мои")) shouldBe null
        SearchNormalizer.findRange("ещё", SearchNormalizer.normalize("еще")) shouldBe (0 until 3)
    }

    test("a match is located in the raw text even when normalising changes its length") {
        fun found(body: String, query: String) =
            SearchNormalizer.findRange(body, SearchNormalizer.normalize(query))?.let { body.substring(it) }
        found("Hẹn gặp ở Đà Nẵng nhé", "da nang") shouldBe "Đà Nẵng"
        found("Die Größe passt", "grosse") shouldBe "Größe"
        found("นำเอกสารมาด้วย", "เอกสาร") shouldBe "เอกสาร"
        found("นำเอกสารมาด้วย", "นำ") shouldBe "นำ"
        found("Ｈello   World", "hello world") shouldBe "Ｈello   World"
        found("no match here", "xyz") shouldBe null
        found("anything", "") shouldBe null
    }

    test("BoundedText truncates and flags") {
        val t = BoundedText.of("a".repeat(5000))!!
        t.value.length shouldBe Limits.MAX_TEXT_CHARS
        t.truncated shouldBe true
        BoundedText.of("") shouldBe null
    }
})
