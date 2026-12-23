package dev.quietinbox.core.parser

import java.text.Normalizer

/**
 * Shared, conservative text heuristics. Each rule must be explainable and is exercised by
 * synthetic fixtures. None of these were copied from any third-party rule set.
 */
object TextHeuristics {
    private val systemNoticePatterns: List<Regex> = listOf(
        Regex("""^(missed (voice|video )?call|incoming (voice|video )?call|calling…?|ongoing call)$""", RegexOption.IGNORE_CASE),
        Regex("""^(未接來電|未接来电|來電|来电|通話中|通话中|語音通話|视频通话|視訊通話)$"""),
        Regex("""^(backup|backing up|restoring|synchronising|syncing)\b.*""", RegexOption.IGNORE_CASE),
        Regex("""^(正在備份|正在还原|正在同步|正在載入|正在加载).*"""),
    )

    /**
     * The form in which wording is compared: composed letters, plain spaces and apostrophes, no
     * invisible direction marks (Arabic notifications are full of them), no closing full stop, lower
     * case. Only ever used to compare; what is stored is the text as it was posted.
     */
    fun fold(text: String): String = plain(text).trimEnd('.', '。', '…', '।').trim().lowercase()

    private fun plain(text: String): String {
        val plain = StringBuilder(text.length)
        for (c in Normalizer.normalize(text, Normalizer.Form.NFC)) {
            when (c) {
                '\u200E', '\u200F', '\u061C', in '\u202A'..'\u202E', in '\u2066'..'\u2069' -> Unit
                '\u00A0', '\u202F' -> plain.append(' ')
                '\u2019' -> plain.append('\'')
                else -> plain.append(c)
            }
        }
        return plain.trim().toString()
    }

    /**
     * Placeholder bodies used by messaging apps when the user disabled previews, or by the
     * platform when it redacted the notification, in every language of [LocalizedPhrases].
     */
    fun isPreviewPlaceholder(body: String?): Boolean {
        if (body == null) return false
        val t = fold(body)
        return t in LocalizedPhrases.newMessage || t in LocalizedPhrases.hiddenByAndroid || t in LocalizedPhrases.checkingForMessages
    }

    /** Returns (messageCount, conversationCount) if [text] is a bare summary line. */
    fun parseSummary(text: String?): Pair<Int?, Int?>? {
        if (text == null) return null
        val t = plain(text)
        for (pattern in LocalizedPhrases.counts) {
            val m = pattern.regex.matchEntire(t) ?: continue
            // A number no Int can hold is not a count of messages, so the line is an ordinary text.
            // It used to throw here, and the whole notification was lost to a parse error.
            val nums = m.groupValues.drop(1).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: return null }
            return if (pattern.chatsFirst) Pair(nums.getOrNull(1), nums.getOrNull(0)) else Pair(nums.getOrNull(0), nums.getOrNull(1))
        }
        return null
    }

    fun looksLikeSystemNotice(text: String?): Boolean {
        if (text == null) return false
        val t = text.trim()
        return systemNoticePatterns.any { it.matches(t) }
    }

    /**
     * Splits `Sender: body` / `Sender：body` / `Sender - body` prefixes used by inbox-style lines.
     * Only accepted when the prefix is short and does not contain the separator itself.
     */
    fun splitSenderPrefix(line: String): Pair<String, String>? {
        val separators = listOf(": ", "：", " - ")
        for (sep in separators) {
            val idx = line.indexOf(sep)
            if (idx <= 0 || idx > 48) continue
            val sender = line.substring(0, idx).trim()
            val body = line.substring(idx + sep.length).trim()
            if (sender.isEmpty() || body.isEmpty()) continue
            if (sender.any { it == '\n' }) continue
            // Avoid splitting URLs / times like "12:30" or "http://".
            if (sep == ": " && sender.all(Char::isDigit)) continue
            if (sender.endsWith("http") || sender.endsWith("https")) continue
            return sender to body
        }
        return null
    }
}
