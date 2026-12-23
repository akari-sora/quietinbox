package dev.quietinbox.core.model

import java.text.Normalizer

/**
 * Text normalisation used *only* for search. Equality/dedup never uses this: it deliberately
 * collapses whitespace, width, case and accent differences that dedup must preserve.
 *
 * Accents are dropped because people type without them: "xin chao" finds "Xin chào", "manana"
 * finds "mañana", and an Arabic word is found with or without its vowel signs. Marks that are part
 * of the spelling (Thai and Indic vowels) stay, and so does the one that makes Russian й a letter of
 * its own. A curly apostrophe is the straight one: a keyboard writes either.
 *
 * A change to [normalize] or [tokens] makes the tokens of stored messages stale: raise
 * [INDEX_VERSION] with it, so `SearchIndexUpgrade` writes them again.
 */
object SearchNormalizer {
    /** Version of what [normalize] and [tokens] produce. 2: accents, combining marks, Thai. */
    const val INDEX_VERSION: Int = 2

    fun normalize(input: String): String {
        val out = StringBuilder(input.length)
        appendNormalized(input, out)
        return out.toString().trim()
    }

    /**
     * Where [normalizedQuery] occurs in [body], as offsets into the raw text, or null. Normalising
     * can change the length (ß, full-width forms, dropped accents), so the search runs over
     * clusters — a character with the marks that follow it — and remembers where each came from.
     */
    fun findRange(body: String, normalizedQuery: String): IntRange? {
        if (normalizedQuery.isEmpty()) return null
        val out = StringBuilder(body.length)
        val starts = ArrayList<Int>(body.length)
        val ends = ArrayList<Int>(body.length)
        var i = 0
        while (i < body.length) {
            var j = i + Character.charCount(body.codePointAt(i))
            while (j < body.length && isMark(body.codePointAt(j))) j += Character.charCount(body.codePointAt(j))
            val before = out.length
            appendNormalized(body.substring(i, j), out)
            repeat(out.length - before) { starts += i; ends += j }
            i = j
        }
        val at = out.indexOf(normalizedQuery)
        return if (at < 0) null else starts[at] until ends[at + normalizedQuery.length - 1]
    }

    private fun appendNormalized(input: String, out: StringBuilder) {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFKD)
        val kept = StringBuilder(decomposed.length)
        for (ch in decomposed) if (!isIgnorable(ch) || (ch == BREVE && kept.endsWith('и', ignoreCase = true))) kept.append(ch)
        for (ch in Normalizer.normalize(kept, Normalizer.Form.NFKC)) {
            if (ch.isWhitespace()) {
                if (!out.endsWith(' ')) out.append(' ')
            } else {
                val lower = ch.lowercaseChar()
                out.append(FOLDED[lower] ?: if (lower > '9' && lower.isDigit()) Character.digit(lower, 10).toString() else lower.toString())
            }
        }
    }

    /** Signs a reader does not notice when they are missing: accents, Arabic and Hebrew vowel signs, joiners. */
    private fun isIgnorable(ch: Char): Boolean = when (ch) {
        in '\u0300'..'\u036F', '\u00AD', '\u0640',
        in '\u064B'..'\u065F', '\u0670', in '\u06D6'..'\u06DC', in '\u06DF'..'\u06E8', in '\u06EA'..'\u06ED',
        in '\u0591'..'\u05BD', '\u05BF', '\u05C1', '\u05C2', '\u05C4', '\u05C5', '\u05C7',
        in '\u200B'..'\u200F', in '\u202A'..'\u202E', in '\u2060'..'\u2069', in '\uFE00'..'\uFE0F', '\uFEFF',
        -> true
        else -> false
    }

    private const val BREVE = '\u0306'

    /** Letters and signs that have no decomposition but are commonly typed as the plain one. */
    private val FOLDED: Map<Char, String> = mapOf(
        'đ' to "d", 'ø' to "o", 'ł' to "l", 'ı' to "i", 'ß' to "ss", 'œ' to "oe", 'æ' to "ae",
        '\u2018' to "'", '\u2019' to "'",
        '\u0649' to "\u064A", '\u06CC' to "\u064A", '\u06A9' to "\u0643", '\u0629' to "\u0647",
    )

    /**
     * Query tokens: the subset of index tokens a query must match. Words of 3+ characters use only
     * their 3-grams (so "hell" finds "hello"); shorter ones use the whole word. Scripts written
     * without spaces use bigrams, or the single character when the run is one character long.
     */
    fun queryTokens(normalized: String): Set<String> {
        val out = LinkedHashSet<String>()
        forEachRun(normalized) { word, chars ->
            when {
                chars != null -> if (chars.size == 1) out += chars[0] else for (k in 0 until chars.size - 1) out += chars[k] + chars[k + 1]
                word.length >= 3 -> for (k in 0..word.length - 3) out += word.substring(k, k + 3)
                else -> out += word
            }
        }
        return out
    }

    /**
     * Index tokens: whole words plus their 3-grams; for scripts written without spaces, every
     * character plus its bigrams. Deterministic and side-effect free; [queryTokens] produces a
     * subset of these.
     */
    fun tokens(normalized: String): Set<String> {
        val out = LinkedHashSet<String>()
        forEachRun(normalized) { word, chars ->
            if (chars != null) {
                out += chars
                for (k in 0 until chars.size - 1) out += chars[k] + chars[k + 1]
            } else {
                out += word
                if (word.length >= 3) for (k in 0..word.length - 3) out += word.substring(k, k + 3)
            }
        }
        return out
    }

    /** Calls [block] with each run; the character list is given only for scripts without spaces. */
    private inline fun forEachRun(normalized: String, block: (word: String, chars: List<String>?) -> Unit) {
        var i = 0
        val n = normalized.length
        while (i < n) {
            val first = normalized.codePointAt(i)
            if (!isWordCharacter(first)) {
                i += Character.charCount(first)
                continue
            }
            val spaceless = isSpaceless(first)
            val chars = if (spaceless) ArrayList<String>() else null
            var j = i
            while (j < n) {
                val c = normalized.codePointAt(j)
                if (!isWordCharacter(c) || isSpaceless(c) != spaceless) break
                chars?.add(String(Character.toChars(c)))
                j += Character.charCount(c)
            }
            block(normalized.substring(i, j), chars)
            i = j
        }
    }

    /** A vowel sign or tone mark belongs to its word: without it Thai and Hindi words fall apart. */
    private fun isWordCharacter(cp: Int): Boolean = Character.isLetterOrDigit(cp) || isMark(cp)

    private fun isMark(cp: Int): Boolean = when (Character.getType(cp).toByte()) {
        Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
        else -> false
    }

    /** Scripts that do not put spaces between words, so a whole sentence would be one "word". */
    private fun isSpaceless(cp: Int): Boolean {
        if (isCjk(cp)) return true
        val block = Character.UnicodeBlock.of(cp) ?: return false
        return block == Character.UnicodeBlock.THAI ||
            block == Character.UnicodeBlock.LAO ||
            block == Character.UnicodeBlock.KHMER ||
            block == Character.UnicodeBlock.MYANMAR
    }

    fun isCjk(cp: Int): Boolean {
        val block = Character.UnicodeBlock.of(cp) ?: return false
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_B ||
            block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS ||
            block == Character.UnicodeBlock.HIRAGANA ||
            block == Character.UnicodeBlock.KATAKANA ||
            block == Character.UnicodeBlock.HANGUL_SYLLABLES ||
            block == Character.UnicodeBlock.BOPOMOFO
    }
}
