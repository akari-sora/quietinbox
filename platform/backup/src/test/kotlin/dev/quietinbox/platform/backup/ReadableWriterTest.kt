package dev.quietinbox.platform.backup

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

    fun render(html: Boolean, words: ReadableWords = words(), block: ReadableWriter.() -> Unit): String {
        val out = StringWriter()
        val writer = if (html) HtmlWriter(out, words, zone) else CsvWriter(out, words, zone)
        writer.begin()
        writer.block()
        writer.end()
        return out.toString()
    }

    test("a message cannot put markup, a script or a remote picture into the page") {
        val page = render(html = true) {
            conversation("<b>T</b>", "App")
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
            conversation("T", "App")
            message(message("one"))
            message(message("two"))
        }
        page shouldContain "<html lang=\"ar\" dir=\"rtl\">"
        page.split("<h3>").size shouldBe 2
        page shouldContain "Not encrypted"
    }

    test("uncertain and incomplete copies keep their marks, and gaps are listed") {
        val page = render(html = true) {
            conversation("T", "App")
            message(message("hi", notes = listOf("possible repeat", "shortened")))
            gaps(listOf(at to "Possible gap A – B"))
        }
        page shouldContain "possible repeat · shortened"
        page shouldContain "<li>Possible gap A – B</li>"
        page.split("<section>").size shouldBe page.split("</section>").size
    }

    test("a table quotes commas, quotes and line breaks, and sorts by time") {
        render(html = false) {
            conversation("T", "App")
            message(message("a, \"b\"\nc", notes = listOf("x", "y")))
        } shouldBe "\uFEFF\"Time\",\"App\",\"Conversation\",\"Sender\",\"Message\",\"Notes\"\r\n" +
            "\"2023-11-15 06:13:20\",\"App\",\"T\",\"Alice\",\"a, \"\"b\"\"\nc\",\"x; y\"\r\n"
    }

    test("a message that looks like a formula stays text in a spreadsheet") {
        for (start in listOf("=", "+", "-", "@")) {
            render(html = false) {
                conversation("T", "App")
                message(message("${start}HYPERLINK(1)"))
            } shouldContain "\"'${start}HYPERLINK(1)\""
        }
    }

    test("times in a table keep ASCII digits in every language") {
        render(html = false, words(Locale.forLanguageTag("ar-EG"), rtl = true)) {
            conversation("T", "App")
            message(message("x"))
            gaps(listOf(null to "gap"))
        } shouldContain "\"2023-11-15 06:13:20\""
    }
})
