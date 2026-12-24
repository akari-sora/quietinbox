package dev.quietinbox.platform.backup

import kotlinx.serialization.json.Json
import java.io.BufferedWriter

/**
 * What one restore can hold. The side that writes and the side that reads count with the same
 * code: an export used to say "Done" for a file that every later restore refused as too large.
 *
 * The limits are constructor parameters only so unit tests can hit them without allocating the
 * production bounds; production always uses the [BackupLimits] defaults.
 */
internal class BackupMeter(
    val maxLineChars: Int = BackupLimits.MAX_LINE_CHARS,
    val maxRecords: Int = BackupLimits.MAX_RECORDS,
    val maxStagedMediaBytes: Long = BackupLimits.MAX_STAGED_MEDIA_BYTES,
    val maxStagedTextChars: Long = BackupLimits.MAX_STAGED_TEXT_CHARS,
) {
    private var records = 0
    private var mediaBytes = 0L
    private var textChars = 0L

    /** The first limit the records went past, or null while a restore can hold them all. */
    var exceeded: String? = null
        private set

    /** Counts one record, [lineChars] long without its line end. */
    fun add(record: BackupRecord, lineChars: Int) {
        // Only the base64 payload belongs to the separate media budget. Media metadata,
        // including its JSON envelope, must share the text budget with every other record:
        // otherwise empty payloads with large mimeType values bypass both aggregate bounds.
        val payloadChars = (record as? BackupRecord.Media)?.dataBase64?.length ?: 0
        records++
        textChars += lineChars.toLong() - payloadChars
        mediaBytes += payloadChars * 3L / 4
        if (exceeded == null) {
            exceeded = when {
                lineChars > maxLineChars -> "line"
                records > maxRecords -> "records"
                textChars > maxStagedTextChars -> "text"
                mediaBytes > maxStagedMediaBytes -> "media"
                else -> null
            }
        }
    }
}

/** Writes the record stream [BackupStager] reads, and knows whether it will be able to. */
internal class BackupWriter(private val json: Json, private val out: BufferedWriter, private val meter: BackupMeter = BackupMeter()) {
    val restorable: Boolean get() = meter.exceeded == null

    fun write(record: BackupRecord) {
        val line = json.encodeToString(BackupRecord.serializer(), record)
        out.write(line)
        out.write("\n")
        meter.add(record, line.length)
    }

    fun flush() = out.flush()
}
