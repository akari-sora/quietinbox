package dev.quietinbox.platform.backup

import dev.quietinbox.platform.storage.db.QuietInboxDatabase
import kotlinx.serialization.json.Json
import java.io.BufferedReader

/** Staging refused the stream; [reason] is reported verbatim as [BackupResult.Failed]. */
internal class StagingException(val reason: BackupResult.Reason, message: String? = null) : Exception(message)

/** Everything a restore holds in memory after the whole stream verified. */
internal class Staged(
    val manifest: BackupRecord.Manifest,
    val sources: List<BackupRecord.Source>,
    val conversations: List<BackupRecord.Conversation>,
    val messages: List<BackupRecord.Message>,
    val revisions: List<BackupRecord.Revision>,
    val media: List<BackupRecord.Media>,
    val end: BackupRecord.End,
)

/**
 * Reads the decrypted newline-delimited record stream and holds it until the manifest, the end
 * record and every count agree. Nothing here touches the vault: a rejected stream leaves the
 * existing data untouched by construction.
 *
 * What it can hold is counted by [BackupMeter], as the export counts it. [newMeter] is a
 * parameter only so unit tests can use small limits.
 */
internal class BackupStager(private val json: Json, internal val newMeter: () -> BackupMeter = { BackupMeter() }) {
    /** A phone with a small heap runs out before the limits do; that is the same answer, not a crash. */
    fun stage(reader: BufferedReader): Staged = try {
        hold(reader)
    } catch (_: OutOfMemoryError) {
        throw StagingException(BackupResult.Reason.TOO_LARGE, "memory")
    }

    private fun hold(reader: BufferedReader): Staged {
        val meter = newMeter()
        var manifest: BackupRecord.Manifest? = null
        val sources = ArrayList<BackupRecord.Source>()
        val conversations = ArrayList<BackupRecord.Conversation>()
        val messages = ArrayList<BackupRecord.Message>()
        val revisions = ArrayList<BackupRecord.Revision>()
        val media = ArrayList<BackupRecord.Media>()
        var end: BackupRecord.End? = null
        while (true) {
            val line = readBoundedLine(reader, meter.maxLineChars) ?: break
            if (end != null) throw StagingException(BackupResult.Reason.COUNT_MISMATCH, "data after end")
            val r = json.decodeFromString(BackupRecord.serializer(), line)
            meter.add(r, line.length)
            meter.exceeded?.let { throw StagingException(BackupResult.Reason.TOO_LARGE, it) }
            when (r) {
                is BackupRecord.Manifest -> {
                    if (manifest != null) throw StagingException(BackupResult.Reason.BAD_HEADER, "duplicate manifest")
                    if (r.formatVersion != BackupCrypto.FORMAT_VERSION.toInt() || r.schemaVersion > QuietInboxDatabase.VERSION) {
                        throw StagingException(BackupResult.Reason.UNSUPPORTED_VERSION, "format ${r.formatVersion} schema ${r.schemaVersion}")
                    }
                    manifest = r
                }
                is BackupRecord.Source -> sources += r
                is BackupRecord.Conversation -> conversations += r
                is BackupRecord.Message -> messages += r
                is BackupRecord.Revision -> revisions += r
                is BackupRecord.Media -> media += r
                is BackupRecord.End -> end = r
            }
            if (manifest == null) throw StagingException(BackupResult.Reason.BAD_HEADER, "manifest must come first")
        }
        val m = manifest ?: throw StagingException(BackupResult.Reason.TRUNCATED, "no manifest")
        val e = end ?: throw StagingException(BackupResult.Reason.TRUNCATED, "no end record")
        val actual = Counts(sources.size, conversations.size, messages.size, revisions.size, media.size)
        if (actual != e.actual) throw StagingException(BackupResult.Reason.COUNT_MISMATCH, "end counts")
        if (m.expected.copy(media = actual.media) != actual) throw StagingException(BackupResult.Reason.COUNT_MISMATCH, "manifest counts")
        return Staged(m, sources, conversations, messages, revisions, media, e)
    }

    /**
     * Reads an LF- or CRLF-delimited record without buffering more than [maxChars]. A bare CR is
     * malformed, not ignorable padding: deleting it can change a JSON value and permits an
     * arbitrarily long CR-only stream to evade the line bound. Escaped JSON \r is unaffected.
     */
    private fun readBoundedLine(reader: BufferedReader, maxChars: Int): String? {
        val sb = StringBuilder()
        while (true) {
            val c = reader.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString()
            if (c == '\r'.code) {
                if (reader.read() == '\n'.code) return sb.toString()
                throw StagingException(BackupResult.Reason.BAD_HEADER, "record line ending")
            }
            if (sb.length >= maxChars) throw StagingException(BackupResult.Reason.TOO_LARGE, "line")
            sb.append(c.toChar())
        }
    }
}
