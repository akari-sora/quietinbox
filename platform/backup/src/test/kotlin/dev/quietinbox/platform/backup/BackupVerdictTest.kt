package dev.quietinbox.platform.backup

import dev.quietinbox.platform.storage.db.QuietInboxDatabase
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Reader
import java.io.StringWriter

/**
 * The export says whether this version can restore the file. That is only worth something when the
 * restore comes to the same answer, so both sides get the same stream one below, at and one above
 * each limit.
 */
class BackupVerdictTest : FunSpec({
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; classDiscriminator = "type" }
    val counts = Counts(sources = 1, media = 2)
    val records = listOf(
        BackupRecord.Manifest(BackupCrypto.FORMAT_VERSION.toInt(), QuietInboxDatabase.VERSION, "synthetic", 1L, counts),
        BackupRecord.Source("synthetic.chat", "Chat", true, false, null, false, 1L, null),
        BackupRecord.Media(1, null, "image/png", null, null, 1L, "AQID"),
        BackupRecord.Media(2, null, "image/png", null, null, 1L, "AQIDBAUG"),
        BackupRecord.End(counts),
    )
    val lines = records.map { json.encodeToString(BackupRecord.serializer(), it) }

    /** What the export says, and the reason the restore gives, or null when it takes the file. */
    fun verdicts(meter: () -> BackupMeter): Pair<Boolean, BackupResult.Reason?> {
        val file = StringWriter()
        val writer = BackupWriter(json, BufferedWriter(file), meter())
        records.forEach(writer::write)
        writer.flush()
        val refused = try {
            BackupStager(json, meter).stage(file.toString().reader().buffered())
            null
        } catch (e: StagingException) {
            e.reason
        }
        return writer.restorable to refused
    }

    val longest = lines.maxOf { it.length }
    val text = lines.sumOf { it.length.toLong() } - 12 // less the two base64 payloads
    val limits = mapOf<String, (Int) -> BackupMeter>(
        "line" to { BackupMeter(maxLineChars = longest + it) },
        "records" to { BackupMeter(maxRecords = records.size + it) },
        "text" to { BackupMeter(maxStagedTextChars = text + it) },
        "media" to { BackupMeter(maxStagedMediaBytes = 9L + it) },
    )
    for ((name, meter) in limits) {
        test("export and restore agree around the $name limit") {
            withClue("one below") { verdicts { meter(1) } shouldBe (true to null) }
            withClue("at the limit") { verdicts { meter(0) } shouldBe (true to null) }
            withClue("one above") { verdicts { meter(-1) } shouldBe (false to BackupResult.Reason.TOO_LARGE) }
        }
    }

    test("a file past a limit is still written to its end") {
        val file = StringWriter()
        val writer = BackupWriter(json, BufferedWriter(file), BackupMeter(maxRecords = 1))
        records.forEach(writer::write)
        writer.flush()
        file.toString() shouldBe lines.joinToString("\n", postfix = "\n")
        writer.restorable shouldBe false
    }

    test("a phone that runs out of memory while it reads answers too large") {
        val source = object : Reader() {
            override fun read(buffer: CharArray, offset: Int, length: Int): Int = throw OutOfMemoryError("synthetic")
            override fun close() = Unit
        }
        val refused = shouldThrow<StagingException> { BackupStager(json).stage(BufferedReader(source)) }
        refused.reason shouldBe BackupResult.Reason.TOO_LARGE
    }
})
