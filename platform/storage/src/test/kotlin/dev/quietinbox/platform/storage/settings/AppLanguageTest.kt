package dev.quietinbox.platform.storage.settings

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.shouldBe

class AppLanguageTest : FunSpec({
    test("a tag from Android is matched whatever region or old code it carries") {
        val expected = mapOf(
            "id" to "id", "in-ID" to "id", "id-ID" to "id",
            "zh-TW" to "zh-Hant", "zh-Hant-HK" to "zh-Hant", "zh-HK" to "zh-Hant",
            "zh-CN" to "zh-Hans", "zh" to "zh-Hans", "zh-Hans-SG" to "zh-Hans",
            "pt" to "pt-BR", "pt-BR" to "pt-BR", "es-419" to "es", "ar-EG" to "ar", "en-GB" to "en",
        )
        for ((tag, choice) in expected) AppLanguage.match(tag)?.tag shouldBe choice
    }

    test("a language QuietInbox does not have is no choice") {
        AppLanguage.match("sw") shouldBe null
    }

    test("every choice is offered once and matches itself") {
        AppLanguage.CHOICES.map { it.tag }.shouldBeUnique()
        for (choice in AppLanguage.CHOICES) AppLanguage.match(choice.tag) shouldBe choice
    }
})
