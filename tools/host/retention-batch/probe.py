#!/usr/bin/env python3
"""Run 15 transaction-boundary cases against the actual RetentionWorker.kt.

HOST ONLY: Android, DI, DAO and transaction implementations are explicit doubles.
This executes RetentionService.runOnce, not an alternate implementation of sweep.
It does not execute Android, Room, SQLCipher, ADB or Gradle. Use
RetentionExpiredBatchTest for the real-vault layer. No network is used.
"""
from __future__ import annotations

import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

STUBS = {
    "Context.kt": """package android.content
import java.io.File
open class Context(val filesDir: File)
""",
    "HiltWorker.kt": """package androidx.hilt.work
annotation class HiltWorker
""",
    "Work.kt": """package androidx.work
import android.content.Context
import java.util.concurrent.TimeUnit
open class WorkerParameters
abstract class CoroutineWorker(val context: Context, val params: WorkerParameters) {
 val isStopped = false
 abstract suspend fun doWork(): Result
 class Result { companion object { fun retry() = Result(); fun success() = Result(); fun failure() = Result() } }
}
enum class ExistingPeriodicWorkPolicy { KEEP }
class PeriodicWorkRequestBuilder<T>(n: Long, unit: TimeUnit) { fun build() = Any() }
class WorkManager { fun enqueueUniquePeriodicWork(n: String, p: ExistingPeriodicWorkPolicy, r: Any) {}
 companion object { fun getInstance(c: Context) = WorkManager() } }
""",
    "Inject.kt": """package javax.inject
annotation class Inject
annotation class Singleton
""",
    "Assisted.kt": """package dagger.assisted
annotation class Assisted
annotation class AssistedInject
""",
    "ApplicationContext.kt": """package dagger.hilt.android.qualifiers
annotation class ApplicationContext
""",
    "MediaState.kt": """package dev.quietinbox.core.model
enum class MediaState { FAILED }
""",
    "Settings.kt": """package dev.quietinbox.platform.storage.settings
class Settings(val retentionDays: Int = 30)
class SettingsRepository { suspend fun current() = Settings() }
""",
    "Room.kt": """package androidx.room
import dev.quietinbox.platform.storage.db.QuietInboxDatabase
suspend fun <T> QuietInboxDatabase.withTransaction(block: suspend () -> T): T = transaction(block)
""",
    "Database.kt": """package dev.quietinbox.platform.storage.db
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class Row(val id: Long, val conversationId: Long, val expires: Long?, val observedAtEpochMs: Long = 0)
data class Blob(val id: Long, val messageId: Long, val fileName: String, val thumbFileName: String? = null)
class Tx(val database: QuietInboxDatabase): AbstractCoroutineContextElement(Key) { companion object Key: CoroutineContext.Key<Tx> }
class QuietInboxDatabase {
 val rows = linkedMapOf<Long, Row>()
 val blobs = linkedMapOf<Long, Blob>()
 val selectedInTransaction = mutableListOf<Boolean>()
 val batchSizes = mutableListOf<Int>()
 val rebuilt = mutableListOf<Long>()
 var beforeNextTransaction: (() -> Unit)? = null
 var onCommit: (() -> Unit)? = null
 var failureAt: String? = null
 var maxReads = 100
 private val lock = Mutex()
 suspend fun inside() = coroutineContext[Tx]?.database === this
 suspend fun <T> access(block: () -> T): T = if (inside()) block() else lock.withLock { block() }
 suspend fun <T> transaction(block: suspend () -> T): T {
  check(!inside()) { "unexpected nested transaction" }
  return lock.withLock {
   beforeNextTransaction?.let { beforeNextTransaction = null; it() }
   val r = rows.toMap(); val b = blobs.toMap(); val p = rebuilt.toList()
   try { val result = withContext(Tx(this)) { block() }; onCommit?.invoke(); result }
   catch (e: Throwable) { rows.clear(); rows.putAll(r); blobs.clear(); blobs.putAll(b); rebuilt.clear(); rebuilt.addAll(p); throw e }
  }
 }
 fun messageDao() = MessageDao(this)
 fun mediaDao() = MediaDao(this)
 fun conversationDao() = ConversationDao(this)
 fun journalDao() = EmptyDao()
 fun suppressionDao() = EmptyDao()
 fun diagnosticsDao() = EmptyDao()
 fun healthDao() = EmptyDao()
 fun checkpointDao() = EmptyDao()
 fun fail(at: String) {
  if (failureAt == at) throw IllegalStateException("synthetic $at failure")
  if (failureAt == "cancel:$at") throw kotlinx.coroutines.CancellationException("synthetic cancellation")
 }
}
class DatabaseHolder(private val database: QuietInboxDatabase) { suspend fun db() = database }
class VaultUnavailableException: Exception()
class VaultMaintenance { var refused = false; suspend fun <T> work(block: suspend () -> T): T? = if (refused) null else block() }
class MessageDao(private val db: QuietInboxDatabase) {
 suspend fun expiredIds(now: Long, limit: Int): List<Long> {
  check(db.selectedInTransaction.size < db.maxReads) { "read bound exceeded" }
  db.selectedInTransaction += db.inside()
  return db.access { db.fail("select"); db.rows.values.filter { it.expires != null && it.expires < now }.take(limit).map { it.id }.also { db.batchSizes += it.size } }
 }
 suspend fun conversationIdsOf(ids: List<Long>) = db.access { ids.mapNotNull { db.rows[it]?.conversationId }.distinct() }
 suspend fun delete(ids: List<Long>) = db.access { db.fail("delete"); ids.forEach { db.rows.remove(it) }; Unit }
 suspend fun pendingMedia(limit: Int): List<Row> = emptyList()
 suspend fun settlePendingMedia(id: Long, state: String): Int = 0
}
class MediaDao(private val db: QuietInboxDatabase) {
 suspend fun forMessages(ids: List<Long>) = db.access { db.blobs.values.filter { it.messageId in ids } }
 suspend fun delete(ids: List<Long>) = db.access { db.fail("media"); ids.forEach { db.blobs.remove(it) }; Unit }
 suspend fun orphans() = db.access { db.blobs.values.filter { it.messageId !in db.rows } }
 suspend fun allFileNames() = db.access { db.blobs.values.flatMap { listOfNotNull(it.fileName, it.thumbFileName) } }
}
class ConversationDao(private val db: QuietInboxDatabase) {
 suspend fun rebuildProjection(ids: List<Long>, now: Long) = db.access { db.fail("projection"); db.rebuilt.addAll(ids); Unit }
 suspend fun deleteEmptyOlderThan(before: Long): Int = 0
}
class EmptyDao {
 suspend fun deleteExpired(n: Long): Int = 0
 suspend fun deleteBefore(n: Long): Int = 0
 suspend fun deleteGapsBefore(n: Long): Int = 0
 suspend fun deleteSessionsBefore(n: Long): Int = 0
 suspend fun deleteSummariesBefore(n: Long): Int = 0
 suspend fun deleteStale(n: Long): Int = 0
}
""",
}

PROBE = r'''import android.content.Context
import dev.quietinbox.platform.storage.db.*
import dev.quietinbox.platform.storage.retention.*
import dev.quietinbox.platform.storage.settings.SettingsRepository
import kotlinx.coroutines.runBlocking
import java.nio.file.Files

private const val NOW = 10_000_000L
private class Fixture: AutoCloseable {
 val root = Files.createTempDirectory("quietinbox-retention-probe-").toFile()
 val db = QuietInboxDatabase()
 val dir = MediaDirectory(Context(root))
 val maintenance = VaultMaintenance()
 val service = RetentionService(DatabaseHolder(db), SettingsRepository(), dir, maintenance)
 fun row(id: Long = 1, expiry: Long? = NOW - 1, media: Boolean = false) {
  db.rows[id] = Row(id, 1, expiry)
  if (media) {
   db.blobs[id] = Blob(id, id, "blob-$id", "thumb-$id")
   dir.dir.mkdirs()
   dir.file("blob-$id").writeText("synthetic encrypted bytes")
   dir.file("thumb-$id").writeText("synthetic thumbnail bytes")
  }
 }
 override fun close() { root.deleteRecursively() }
}
private fun equal(expected: Any?, actual: Any?, label: String) {
 check(expected == actual) { "$label expected=$expected actual=$actual" }
}
fun main() = runBlocking {
 var failed = 0; var total = 0
 suspend fun test(name: String, body: suspend (Fixture) -> Unit) {
  total++
  Fixture().use { f ->
   try { body(f); println("PASS\t$name") }
   catch (e: Throwable) { failed++; println("FAIL\t$name\t${e::class.simpleName}: ${e.message}") }
  }
 }
 test("empty batch exits and reports zero") { f -> equal(0, f.service.runOnce(NOW)!!.deletedMessages, "count"); equal(listOf(0), f.db.batchSizes, "pages") }
 test("expired batch selection is inside transaction") { f -> f.row(); f.service.runOnce(NOW); equal(listOf(true, true), f.db.selectedInTransaction, "select transaction") }
 test("expired body and associated files removed after commit") { f ->
  f.row(media=true)
  f.db.onCommit = { if (f.db.rows.isEmpty() && f.db.selectedInTransaction.size == 1) check(f.dir.file("blob-1").exists()) { "file removed before commit" } }
  equal(1, f.service.runOnce(NOW)!!.deletedMessages, "count"); equal(0, f.db.rows.size, "rows"); equal(0, f.db.blobs.size, "media rows")
  equal(false, f.dir.file("blob-1").exists(), "blob"); equal(false, f.dir.file("thumb-1").exists(), "thumbnail")
 }
 test("live null expiry and exact cutoff are retained") { f ->
  f.row(1, NOW - 1); f.row(2, NOW); f.row(3, NOW + 1); f.row(4, null)
  equal(1, f.service.runOnce(NOW)!!.deletedMessages, "count"); equal(listOf(2L,3L,4L), f.db.rows.keys.toList(), "survivors")
 }
 test("retime committed before transaction preserves row and media") { f ->
  f.row(media=true)
  f.db.beforeNextTransaction = { f.db.rows[1] = f.db.rows.getValue(1).copy(expires=NOW + 100) }
  equal(0, f.service.runOnce(NOW)!!.deletedMessages, "count"); equal(NOW + 100, f.db.rows[1]?.expires, "retimed row")
  equal(1, f.db.blobs.size, "media rows"); equal(true, f.dir.file("blob-1").exists(), "retimed blob")
 }
 test("copy made indefinite before transaction is retained") { f ->
  f.row(); f.db.beforeNextTransaction = { f.db.rows[1] = f.db.rows.getValue(1).copy(expires=null) }
  equal(0, f.service.runOnce(NOW)!!.deletedMessages, "count"); check(f.db.rows.containsKey(1))
 }
 test("a preceding deletion is not counted a second time") { f ->
  f.row(); f.db.beforeNextTransaction = { f.db.rows.remove(1) }
  equal(0, f.service.runOnce(NOW)!!.deletedMessages, "duplicate count")
 }
 for (point in listOf("select", "media", "delete", "projection", "cancel:projection")) {
  test("$point failure preserves complete batch") { f ->
   f.row(media=true); val original = f.db.rows.toMap(); f.db.failureAt=point
   val failure = try { f.service.runOnce(NOW); null } catch (e: Exception) { e }
   check(failure != null) { "failure swallowed" }
   if (point.startsWith("cancel:")) check(failure is kotlinx.coroutines.CancellationException)
   equal(original, f.db.rows, "rows"); equal(1, f.db.blobs.size, "blobs"); equal(0, f.db.rebuilt.size, "projection")
   equal(true, f.dir.file("blob-1").exists(), "file"); equal(true, f.dir.file("thumb-1").exists(), "thumbnail")
  }
 }
 test("1001 expired rows drain bounded 500-row batches") { f ->
  repeat(1001) { f.row(it.toLong() + 1) }; f.row(2000, null)
  equal(1001, f.service.runOnce(NOW)!!.deletedMessages, "count"); equal(listOf(500,500,1,0), f.db.batchSizes, "page sizes")
  equal(listOf(2000L), f.db.rows.keys.toList(), "survivor")
 }
 test("repeat sweep does not count already removed rows") { f -> f.row(); equal(1,f.service.runOnce(NOW)!!.deletedMessages,"first"); equal(0,f.service.runOnce(NOW)!!.deletedMessages,"second") }
 test("maintenance refusal reads no expired rows") { f -> f.row(); f.maintenance.refused=true; equal(null,f.service.runOnce(NOW),"refused"); equal(emptyList<Boolean>(),f.db.selectedInTransaction,"reads") }
 println("RESULT total=$total failed=$failed")
 if (failed != 0) throw IllegalStateException("$failed/$total retention contract cases failed")
}
'''


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, help="Alternate production file for a negative control")
    parser.add_argument("--coroutines-jar", type=Path)
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[3]
    source = args.source or root / "platform/storage/src/main/kotlin/dev/quietinbox/platform/storage/retention/RetentionWorker.kt"
    kotlin = shutil.which("kotlinc")
    java = shutil.which("java")
    if not kotlin or not java:
        print("BLOCKED_ENV: kotlinc and java are required", file=sys.stderr)
        return 2
    kotlin_home = Path(os.environ.get("KOTLIN_HOME", str(Path(kotlin).resolve().parents[1])))
    jar = args.coroutines_jar or kotlin_home / "lib/kotlinx-coroutines-core-jvm.jar"
    if not source.is_file() or not jar.is_file():
        print("BLOCKED_ENV: source file or coroutines JAR unavailable", file=sys.stderr)
        return 2
    raw = source.read_bytes()
    print("source_sha256=" + hashlib.sha256(raw).hexdigest(), flush=True)
    print("source_git_blob=" + hashlib.sha1(b"blob " + str(len(raw)).encode() + b"\0" + raw).hexdigest(), flush=True)
    with tempfile.TemporaryDirectory(prefix="quietinbox-retention-host-") as tmp:
        work = Path(tmp)
        for name, text in STUBS.items():
            (work / name).write_text(text, encoding="utf-8")
        (work / "RetentionProbe.kt").write_text(PROBE, encoding="utf-8")
        output = work / "retention-probe.jar"
        try:
            compiled = subprocess.run(
                [kotlin, str(source), *[str(work / n) for n in STUBS], str(work / "RetentionProbe.kt"),
                 "-cp", str(jar), "-include-runtime", "-d", str(output)],
                capture_output=True, text=True, timeout=90,
            )
            if compiled.returncode:
                print(compiled.stdout, end="")
                print(compiled.stderr, end="", file=sys.stderr)
                return compiled.returncode
            result = subprocess.run([java, "-cp", str(output) + os.pathsep + str(jar), "RetentionProbeKt"], timeout=30)
            return result.returncode
        except subprocess.TimeoutExpired as e:
            print("FAIL: host probe exceeded its process deadline: " + str(e), file=sys.stderr)
            return 1


if __name__ == "__main__":
    raise SystemExit(main())
