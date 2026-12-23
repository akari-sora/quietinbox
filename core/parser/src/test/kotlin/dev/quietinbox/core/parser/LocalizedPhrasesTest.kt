package dev.quietinbox.core.parser

import dev.quietinbox.core.model.ContentStatus
import dev.quietinbox.core.testing.Fixtures
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe

/** Synthetic wording, except Android's own sentences: see [LocalizedPhrases]. */
class LocalizedPhrasesTest : FunSpec({
    val parser = StandardParser()

    test("every phrase is written in the form it is compared in, or it could never match") {
        val all = LocalizedPhrases.hiddenByAndroid + LocalizedPhrases.newMessage +
            LocalizedPhrases.checkingForMessages + LocalizedPhrases.sentYouAMessage
        all.filter { it != TextHeuristics.fold(it) }.shouldBeEmpty()
    }

    test("a count of new messages is a summary in every language") {
        val lines = mapOf(
            "5 new messages from 2 chats" to Pair(5, 2),
            "5 則新訊息" to Pair(5, null),
            "来自 2 个对话的 5 条新消息" to Pair(5, 2),
            "5件の新着メッセージ" to Pair(5, null),
            "新着メッセージが5件あります" to Pair(5, null),
            "2件のチャットから5件の新着メッセージ" to Pair(5, 2),
            "새 메시지 5개" to Pair(5, null),
            "채팅 2개" to null,
            "2개의 채팅에서 온 메시지 5개" to Pair(5, 2),
            "5 pesan baru" to Pair(5, null),
            "5 pesan baru dari 2 chat" to Pair(5, 2),
            "5 pesan dari 2 obrolan" to Pair(5, 2),
            "5 tin nhắn mới" to Pair(5, null),
            "5 tin nhắn từ 2 cuộc trò chuyện" to Pair(5, 2),
            "5 ข้อความใหม่" to Pair(5, null),
            "ข้อความใหม่ 5 ข้อความ" to Pair(5, null),
            "5 ข้อความจาก 2 แชท" to Pair(5, 2),
            "1 mensaje nuevo" to Pair(1, null),
            "5 mensajes nuevos de 2 chats" to Pair(5, 2),
            "5 mensagens não lidas" to Pair(5, null),
            "5 mensagens de 2 conversas" to Pair(5, 2),
            "1 neue Nachricht" to Pair(1, null),
            "5 neue Nachrichten aus 2 Chats" to Pair(5, 2),
            "5 nouveaux messages" to Pair(5, null),
            "5\u00A0messages de 2\u00A0discussions" to Pair(5, 2),
            "1 новое сообщение" to Pair(1, null),
            "3 новых сообщения" to Pair(3, null),
            "5 новых сообщений из 2 чатов" to Pair(5, 2),
            "5 नए मैसेज" to Pair(5, null),
            "5 बिना पढ़े मैसेज" to Pair(5, null),
            "२ चैट से ५ नए मैसेज" to Pair(5, 2),
            "٥ رسائل جديدة" to Pair(5, null),
            "\u200F5 رسائل من 2 محادثات" to Pair(5, 2),
        )
        lines.forEach { (line, counts) -> withClue(line) { TextHeuristics.parseSummary(line) shouldBe counts } }
    }

    test("a text that only mentions a number of messages stays a message") {
        listOf(
            "3 pesan", "3 mensajes", "3 Nachrichten", "3 сообщения", "3 رسائل", "3 tin nhắn", "3 मैसेज",
            "aku kirim 3 pesan baru", "3 pesan baru dari ibu", "Ich habe 5 neue Nachrichten von dir",
            "3 new messages, call me",
        ).forEach { line ->
            withClue(line) {
                parser.parse(Fixtures.snapshot(Fixtures.bigText("Rani", line))).messages.map { it.body } shouldBe listOf(line)
            }
        }
    }

    test("a number of messages and nothing else is stored as that, not dropped") {
        listOf("3 neue Nachrichten" to 3, "2 mensajes nuevos" to 2, "5件の未読メッセージ" to 5, "읽지 않은 메시지 5개" to 5, "3 new messages" to 3).forEach { (line, count) ->
            withClue(line) {
                val batch = parser.parse(Fixtures.snapshot(Fixtures.bigText("Anna", line)))
                batch.messages.shouldBeEmpty()
                batch.contentStatus shouldBe ContentStatus.SUMMARY_ONLY
                batch.summary?.text shouldBe line
                batch.summary?.messageCount shouldBe count
            }
        }
    }

    test("a count alone is a summary in French, which spells it as English does") {
        TextHeuristics.parseSummary("3 messages") shouldBe Pair(3, null)
    }

    test("you may have new messages is a hidden text in Simplified Chinese, Japanese and Korean too") {
        listOf("您可能有新消息", "你可能有新消息", "新着メッセージがある可能性があります", "새 메시지가 있을 수 있습니다", "새로운 메시지가 있을 수 있습니다.").forEach { line ->
            withClue(line) {
                parser.parse(Fixtures.snapshot(Fixtures.bigText("Anna", line))).messages.single().contentStatus shouldBe ContentStatus.PREVIEW_RESTRICTED_SUSPECTED
            }
        }
    }

    test("a number too large to count is an ordinary text, not a parse error") {
        val line = "99999999999 new messages"
        parser.parse(Fixtures.snapshot(Fixtures.bigText("Rani", line))).messages.map { it.body } shouldBe listOf(line)
    }

    test("a text Android hid is kept and marked, in every language") {
        LocalizedPhrases.hiddenByAndroid shouldHaveSize 19
        LocalizedPhrases.hiddenByAndroid.forEach { line ->
            withClue(line) {
                val message = parser.parse(Fixtures.snapshot(Fixtures.bigText("Bank", line))).messages.single()
                message.body shouldBe line
                message.contentStatus shouldBe ContentStatus.PREVIEW_RESTRICTED_SUSPECTED
            }
        }
    }

    test("a notice that a message was deleted is kept word for word, as one more message") {
        // Nothing is recognised on purpose: the copy of the first text stays, and the notice says
        // what happened to it at the source.
        val shape = Fixtures.messaging(conversationTitle = "Rani") {
            message("Rani", "sampai jumpa jam 7", 1_000)
            message("Rani", "Pesan ini telah dihapus", 2_000)
        }
        val batch = parser.parse(Fixtures.snapshot(shape))
        batch.messages.map { it.body } shouldBe listOf("sampai jumpa jam 7", "Pesan ini telah dihapus")
        batch.contentStatus shouldBe ContentStatus.FULL_STRUCTURED
    }
})
