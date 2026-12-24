package dev.quietinbox.platform.backup

import dev.quietinbox.platform.storage.db.QuietInboxDatabase
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.IOException
import java.io.StringReader

/** Small real-serializer fixtures for the two staging input-bound regressions. */
class BackupStagingBoundsTest : FunSpec({
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; classDiscriminator = "type" }
    fun encode(record: BackupRecord) = json.encodeToString(BackupRecord.serializer(), record)
    fun manifest(counts: Counts) = BackupRecord.Manifest(
        BackupCrypto.FORMAT_VERSION.toInt(), QuietInboxDatabase.VERSION, "synthetic", 1L, counts,
    )
    fun media(id: Long, mime: String = "image/png", data: String = "") =
        BackupRecord.Media(id, null, mime, null, null, 1L, data)
    fun stream(vararg records: BackupRecord) = records.map(::encode)
    fun reader(lines: List<String>) = lines.joinToString("\n", postfix = "\n").reader().buffered()
    fun source(name: String) = BackupRecord.Source("synthetic.chat", name, true, false, null, false, 1L, null)

    test("empty media data cannot exempt oversized mime metadata from the text budget") {
        val counts = Counts(media = 1)
        val lines = stream(manifest(counts), media(1, "m".repeat(512)), BackupRecord.End(counts))
        val budget = lines.first().length + lines.last().length + 256L
        val error = shouldThrow<StagingException> {
            BackupStager(json) { BackupMeter(maxStagedTextChars = budget, maxStagedMediaBytes = 0) }.stage(reader(lines))
        }
        error.reason shouldBe BackupResult.Reason.TOO_LARGE
        error.message shouldBe "text"
    }

    test("small media records accumulate metadata against the same text budget") {
        val counts = Counts(media = 3)
        val lines = stream(manifest(counts), media(1), media(2), media(3), BackupRecord.End(counts))
        val error = shouldThrow<StagingException> {
            BackupStager(json) { BackupMeter(maxStagedTextChars = lines.sumOf { it.length.toLong() } - 1) }
                .stage(reader(lines))
        }
        error.reason shouldBe BackupResult.Reason.TOO_LARGE
        error.message shouldBe "text"
    }

    test("exact metadata budget accepts media while its payload uses the separate byte budget") {
        val counts = Counts(media = 1)
        val blob = media(1, data = "AQID")
        val lines = stream(manifest(counts), blob, BackupRecord.End(counts))
        val budget = lines.sumOf { it.length.toLong() } - blob.dataBase64.length
        val staged = BackupStager(json) { BackupMeter(maxStagedTextChars = budget, maxStagedMediaBytes = 3) }
            .stage(reader(lines))
        staged.media shouldBe listOf(blob)
        val error = shouldThrow<StagingException> {
            BackupStager(json) { BackupMeter(maxStagedTextChars = budget - 1, maxStagedMediaBytes = 3) }.stage(reader(lines))
        }
        error.reason shouldBe BackupResult.Reason.TOO_LARGE
        error.message shouldBe "text"
    }

    test("raw CR inside a JSON value is rejected rather than changing that value") {
        val counts = Counts(sources = 1)
        val lines = stream(manifest(counts), source("ab"), BackupRecord.End(counts))
        val invalid = lines[1].replace("\"ab\"", "\"a\rb\"")
        val error = shouldThrow<StagingException> {
            BackupStager(json).stage(reader(listOf(lines[0], invalid, lines[2])))
        }
        error.reason shouldBe BackupResult.Reason.BAD_HEADER
        error.message shouldBe "record line ending"
    }

    test("JSON-escaped carriage return remains part of the decoded string") {
        val counts = Counts(sources = 1)
        val expected = source("a\rb")
        val staged = BackupStager(json).stage(reader(stream(manifest(counts), expected, BackupRecord.End(counts))))
        staged.sources shouldBe listOf(expected)
    }

    test("a standalone CR after end is rejected instead of disappearing at EOF") {
        val lines = stream(manifest(Counts()), BackupRecord.End(Counts()))
        val text = lines.joinToString("\n", postfix = "\n") + "\r"
        val error = shouldThrow<StagingException> { BackupStager(json).stage(text.reader().buffered()) }
        error.reason shouldBe BackupResult.Reason.BAD_HEADER
        error.message shouldBe "record line ending"
    }

    test("CR-only padding is rejected before a read watchdog can fire") {
        var reads = 0
        val input = object : BufferedReader(StringReader("")) {
            override fun read(): Int {
                reads++
                check(reads <= 32) { "test watchdog: unbounded carriage-return reads" }
                return '\r'.code
            }
        }
        val error = shouldThrow<StagingException> { BackupStager(json) { BackupMeter(maxLineChars = 8) }.stage(input) }
        error.reason shouldBe BackupResult.Reason.BAD_HEADER
        error.message shouldBe "record line ending"
        reads shouldBe 2
    }

    test("LF and CRLF accept a record at the exact line bound") {
        val counts = Counts(sources = 1)
        val lines = stream(manifest(counts), source("n".repeat(512)), BackupRecord.End(counts))
        val maxChars = lines.maxOf { it.length }
        for (separator in listOf("\n", "\r\n")) {
            val text = lines.joinToString(separator, postfix = separator)
            BackupStager(json) { BackupMeter(maxLineChars = maxChars) }.stage(text.reader().buffered()).sources.size shouldBe 1
        }
    }

    test("final record without newline is still accepted") {
        val lines = stream(manifest(Counts()), BackupRecord.End(Counts()))
        BackupStager(json).stage(lines.joinToString("\n").reader().buffered()).end.actual shouldBe Counts()
    }

    test("reader failure during CRLF lookahead propagates unchanged") {
        val sentinel = IOException("synthetic reader failure")
        var first = true
        val input = object : BufferedReader(StringReader("")) {
            override fun read(): Int {
                if (first) { first = false; return '\r'.code }
                throw sentinel
            }
        }
        val error = shouldThrow<IOException> { BackupStager(json).stage(input) }
        (error === sentinel) shouldBe true
    }
})
