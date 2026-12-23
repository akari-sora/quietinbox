package dev.quietinbox.platform.backup

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.StringWriter
import java.time.ZoneId
import java.util.Locale

class ReadableWriterTest : FunSpec({
    val zone = ZoneId.of("Asia/Taipei")
    val at = 1_700_000_000_000L // 2023-11-15 06:13:20 in Taipei

    fun words(locale: Locale = Locale.ENGLISH, rtl: Boolean = false) = ReadableWords(
        locale, rtl, "Copies", "Not encrypted", "Time", "App", "Conversation", "Sender", "Message", "Notes", "Possible gaps",
    )

    fun message(body: String, sender: String = "Alice", self: Boolean = false, notes: List<String> = emptyList()) = ReadableMessage(at, sender, self, body, notes)

    fun render(html: Boolean, words: ReadableWords = words(), separator: Char = ',', block: ReadableWriter.() -> Unit): String {
        val out = StringWriter()
        val writer = if (html) HtmlWriter(out, words, zone) else CsvWriter(out, words, zone, separator)
        writer.begin()
        writer.block()
        writer.end()
        return out.toString()
    }

    test("a message cannot put markup, a script or a remote picture into the page") {
        val page = render(html = true) {
            conversation("<b>T</b>", "App", null)
            message(message("<script>alert(1)</script><img src=\"https://example.org/x\"> & 'q'", sender = "\"><i>"))
        }
        page shouldNotContain "<script"
        page shouldNotContain "<img"
        page shouldNotContain "<b>T</b>"
        page shouldNotContain "<i>"
        page shouldContain "&lt;script&gt;alert(1)&lt;/script&gt;"
        page shouldContain "default-src 'none'"
    }

    test("the page carries its language and direction, and one heading per day") {
        val page = render(html = true, words(Locale.forLanguageTag("ar"), rtl = true)) {
            conversation("T", "App", null)
            message(message("one"))
            message(message("two"))
        }
        page shouldContain "<html lang=\"ar\" dir=\"rtl\">"
        page.split("<h3>").size shouldBe 2
        page shouldContain "Not encrypted"
    }

    test("uncertain and incomplete copies keep their marks, and gaps are listed") {
        val page = render(html = true) {
            conversation("T", "App", null)
            message(message("hi", notes = listOf("possible repeat", "shortened")))
            gaps(listOf(ReadableGap(at, null, "Possible gap A – B")))
        }
        page shouldContain "possible repeat · shortened"
        page shouldContain "<li>Possible gap A – B</li>"
        page.split("<section>").size shouldBe page.split("</section>").size
    }

    test("a table quotes commas, quotes and line breaks, and sorts by time") {
        render(html = false) {
            conversation("T", "App", null)
            message(message("a, \"b\"\nc", notes = listOf("x", "y")))
        } shouldBe "\uFEFF\"Time\",\"App\",\"Conversation\",\"Sender\",\"Message\",\"Notes\"\r\n" +
            "\"2023-11-15 06:13:20\",\"App\",\"T\",\"Alice\",\"a, \"\"b\"\"\nc\",\"x · y\"\r\n"
    }

    test("a message that looks like a formula stays text in a spreadsheet") {
        for (start in listOf("=", "+", "-", "@")) {
            render(html = false) {
                conversation("T", "App", null)
                message(message("${start}HYPERLINK(1)"))
            } shouldContain "\"'${start}HYPERLINK(1)\""
        }
    }

    test("times in a table keep ASCII digits in every language") {
        render(html = false, words(Locale.forLanguageTag("ar-EG"), rtl = true)) {
            conversation("T", "App", null)
            message(message("x"))
            gaps(listOf(ReadableGap(null, null, "gap")))
        } shouldContain "\"2023-11-15 06:13:20\""
    }

    test("a table is split where a spreadsheet of the device's region splits it") {
        for (tag in listOf("de-DE", "id-ID", "in-ID", "fr-FR", "es-ES", "pt-BR", "ru-RU")) withClue(tag) { tableSeparator(Locale.forLanguageTag(tag)) shouldBe ';' }
        for (tag in listOf("en-US", "es-MX", "ja-JP", "zh-TW", "th-TH", "hi-IN")) withClue(tag) { tableSeparator(Locale.forLanguageTag(tag)) shouldBe ',' }
        render(html = false, separator = ';') {
            conversation("T", "App", null)
            message(message("a;b,c"))
        } shouldContain "\"App\";\"T\";\"Alice\";\"a;b,c\";\"\"\r\n"
    }

    test("both forms say that an identity is inferred, and which app a gap belongs to") {
        val block: ReadableWriter.() -> Unit = {
            conversation("Alex", "WhatsApp", "Identity likely")
            message(message("hi", notes = listOf("shortened")))
            conversation("Alex", "WhatsApp", null)
            message(message("other"))
            gaps(listOf(ReadableGap(at, "WhatsApp", "Possible gap"), ReadableGap(null, null, "Unknown gap")))
        }
        val page = render(html = true, block = block)
        page shouldContain "<bdi>WhatsApp</bdi> · Identity likely</small></h2>"
        page shouldContain "<li>Possible gap · <bdi>WhatsApp</bdi></li>"
        page shouldContain "<li>Unknown gap</li>"
        val table = render(html = false, block = block)
        table shouldContain "\"shortened · Identity likely\"\r\n"
        table shouldContain "\"WhatsApp\",\"\",\"\",\"\",\"Possible gap\"\r\n"
    }

    test("two chats of the same name in one app stay two chats in a table that is sorted by time") {
        val table = render(html = false) {
            for ((title, app) in listOf("Alex" to "WhatsApp", "Alex" to "LINE", "Alex" to "WhatsApp", "Alex (2)" to "WhatsApp")) {
                conversation(title, app, null)
                message(message("x"))
            }
        }
        table.lines().filter { it.contains("\"x\"") }.map { line -> line.split("\",\"").let { it[1] to it[2] } } shouldBe
            listOf("WhatsApp" to "Alex", "LINE" to "Alex", "WhatsApp" to "Alex (2)", "WhatsApp" to "Alex (2) (2)")
    }

    test("a Windows line break is a line break, other control characters are replaced") {
        val page = render(html = true) {
            conversation("T", "App", null)
            message(message("a\r\nb\u0007c"))
        }
        page shouldContain "a\r\nb\uFFFDc"
    }
})
