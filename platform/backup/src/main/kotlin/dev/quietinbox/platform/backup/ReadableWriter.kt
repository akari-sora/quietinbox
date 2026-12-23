package dev.quietinbox.platform.backup

import java.io.Writer
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.util.Locale

/** The words of an export in the reader's language, resolved before anything is written. */
internal data class ReadableWords(
    val locale: Locale,
    val rtl: Boolean,
    val title: String,
    val note: String,
    val colTime: String,
    val colApp: String,
    val colConversation: String,
    val colSender: String,
    val colText: String,
    val colNotes: String,
    val gapsTitle: String,
)

internal data class ReadableMessage(
    val atEpochMs: Long,
    val sender: String,
    val isSelf: Boolean,
    val body: String,
    /** What the screen shows as tags: a copy that is uncertain or incomplete must look so here too. */
    val notes: List<String>,
)

/** A time in which something may be missing; [app] is null when it was the whole capture. */
internal data class ReadableGap(val atEpochMs: Long?, val app: String?, val text: String)

/** One conversation after the other, then the gaps. Nothing is kept in memory between calls. */
internal interface ReadableWriter {
    fun begin()

    /** [identity] says that who is behind [title] is inferred or unknown; null when it is proven. */
    fun conversation(title: String, app: String, identity: String?)
    fun message(message: ReadableMessage)
    fun gaps(gaps: List<ReadableGap>)
    fun end()
}

/**
 * A single web page with no script and nothing to load: the policy in its head forbids both, so
 * opening the file cannot tell anyone that it was opened, whatever a message contains.
 */
internal class HtmlWriter(private val out: Writer, private val words: ReadableWords, private val zone: ZoneId) : ReadableWriter {
    private val digits = DecimalStyle.of(words.locale)
    private val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(words.locale).withDecimalStyle(digits)
    private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(words.locale).withDecimalStyle(digits)
    private var open = false
    private var day: LocalDate? = null

    override fun begin() {
        out.write("<!DOCTYPE html>\n<html lang=\"${words.locale.toLanguageTag()}\" dir=\"${if (words.rtl) "rtl" else "ltr"}\">\n<head>\n<meta charset=\"utf-8\">\n")
        out.write("<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'\">\n")
        out.write("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n<meta name=\"referrer\" content=\"no-referrer\">\n")
        out.write("<title>${esc(words.title)}</title>\n<style>$CSS</style>\n</head>\n<body>\n<h1>${esc(words.title)}</h1>\n<p class=\"n\">${esc(words.note)}</p>\n")
    }

    override fun conversation(title: String, app: String, identity: String?) {
        close()
        out.write("<section>\n<h2><bdi>${esc(title)}</bdi> <small><bdi>${esc(app)}</bdi>${if (identity == null) "" else " · " + esc(identity)}</small></h2>\n")
        open = true
        day = null
    }

    override fun message(message: ReadableMessage) {
        val at = Instant.ofEpochMilli(message.atEpochMs).atZone(zone)
        if (at.toLocalDate() != day) {
            day = at.toLocalDate()
            out.write("<h3>${esc(dayFormat.format(at))}</h3>\n")
        }
        out.write("<div class=\"${if (message.isSelf) "m me" else "m"}\"><b><bdi>${esc(message.sender)}</bdi></b>")
        if (message.body.isNotBlank()) out.write("<p dir=\"auto\">${esc(message.body)}</p>")
        val meta = (listOf(timeFormat.format(at)) + message.notes).joinToString(" · ")
        out.write("<small>${esc(meta)}</small></div>\n")
    }

    override fun gaps(gaps: List<ReadableGap>) {
        close()
        if (gaps.isEmpty()) return
        out.write("<section>\n<h2>${esc(words.gapsTitle)}</h2>\n<ul>\n")
        for (gap in gaps) out.write("<li>${esc(gap.text)}${if (gap.app == null) "" else " · <bdi>${esc(gap.app)}</bdi>"}</li>\n")
        out.write("</ul>\n</section>\n")
    }

    override fun end() {
        close()
        out.write("</body>\n</html>\n")
    }

    private fun close() {
        if (open) out.write("</section>\n")
        open = false
    }

    private fun esc(text: String): String = buildString(text.length) {
        for (c in text) when {
            c == '&' -> append("&amp;")
            c == '<' -> append("&lt;")
            c == '>' -> append("&gt;")
            c == '"' -> append("&quot;")
            c == '\'' -> append("&#39;")
            // Other control characters are not allowed in HTML, not even escaped.
            c < ' ' && c != '\n' && c != '\r' && c != '\t' -> append('\uFFFD')
            else -> append(c)
        }
    }

    private companion object {
        const val CSS = "body{font:16px/1.5 system-ui,sans-serif;max-width:44rem;margin:0 auto;padding:1rem;color:#1b1c1a;background:#fbfaf6}" +
            ".n{padding:.75rem 1rem;border:1px solid #b3261e;border-radius:.75rem}" +
            "h2{margin-top:2.5rem;border-bottom:1px solid #c5c7c0}h3{text-align:center;font-size:.85rem;font-weight:500;color:#5d605a}" +
            ".m{width:fit-content;max-width:85%;margin:.4rem 0;padding:.5rem .9rem;border-radius:1rem;background:#eceee6}" +
            ".me{margin-inline-start:auto;background:#cfe8d8}.m p{margin:.15rem 0;white-space:pre-wrap;overflow-wrap:anywhere}small{color:#5d605a;font-weight:400}" +
            "@media(prefers-color-scheme:dark){body{color:#e3e3dd;background:#131411}.m{background:#262823}.me{background:#1f4a35}h2{border-color:#44473f}h3,small{color:#b4b7ad}.n{border-color:#f2b8b5}}"
    }
}

/**
 * What a spreadsheet of the region splits a table at: where the comma is the decimal sign, a
 * semicolon. It is the region of the device that counts, not the language chosen for QuietInbox. The
 * computer that opens the file may be set up differently, so this is the usual case and no promise.
 */
internal fun tableSeparator(region: Locale): Char = if (DecimalFormatSymbols.getInstance(region).decimalSeparator == ',') ';' else ','

/**
 * RFC 4180 but for the [separator], with a byte order mark, which is what makes a spreadsheet read it
 * as UTF-8. Times are plain local times in one fixed form, so that a spreadsheet can sort them in
 * every language.
 */
internal class CsvWriter(private val out: Writer, private val words: ReadableWords, private val zone: ZoneId, private val separator: Char) : ReadableWriter {
    private var title = ""
    private var app = ""
    private var identity: String? = null

    /** Two people of the same name in one app stay two people, also after the table was sorted by time. */
    private val used = HashSet<Pair<String, String>>()

    override fun begin() {
        out.write("\uFEFF")
        row(words.colTime, words.colApp, words.colConversation, words.colSender, words.colText, words.colNotes)
    }

    override fun conversation(title: String, app: String, identity: String?) {
        var name = title
        var number = 2
        while (!used.add(app to name)) name = "$title (${number++})"
        this.title = name
        this.app = app
        this.identity = identity
    }

    override fun message(message: ReadableMessage) =
        row(time(message.atEpochMs), app, title, message.sender, message.body, (message.notes + listOfNotNull(identity)).joinToString(" · "))

    override fun gaps(gaps: List<ReadableGap>) {
        for (gap in gaps) row(gap.atEpochMs?.let(::time).orEmpty(), gap.app.orEmpty(), "", "", "", gap.text)
    }

    override fun end() = Unit

    private fun time(epochMs: Long): String = TIME.format(Instant.ofEpochMilli(epochMs).atZone(zone))

    private fun row(vararg cells: String) {
        cells.joinTo(out, separator.toString(), postfix = "\r\n") { cell ->
            // A message may start like a formula, and a spreadsheet would run it. The apostrophe is
            // the spreadsheet's own mark for "this is text".
            val text = if (cell.isNotEmpty() && cell.first() in "=+-@\t\r") "'$cell" else cell
            "\"" + text.replace("\"", "\"\"") + "\""
        }
    }

    private companion object {
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    }
}
