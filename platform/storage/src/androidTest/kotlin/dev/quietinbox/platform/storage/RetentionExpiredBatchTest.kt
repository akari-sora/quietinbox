package dev.quietinbox.platform.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.identity.IdentityResolver
import dev.quietinbox.core.model.KnownSources
import dev.quietinbox.core.model.MediaState
import dev.quietinbox.core.parser.StandardParser
import dev.quietinbox.core.reconcile.Reconciler
import dev.quietinbox.core.testing.Fixtures
import dev.quietinbox.platform.crypto.KeyMaterial
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.db.MediaBlobEntity
import dev.quietinbox.platform.storage.db.VaultMaintenance
import dev.quietinbox.platform.storage.db.VaultState
import dev.quietinbox.platform.storage.repo.IngestRepository
import dev.quietinbox.platform.storage.retention.MediaDirectory
import dev.quietinbox.platform.storage.retention.RetentionService
import dev.quietinbox.platform.storage.settings.SettingsRepository
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Real-vault counterparts of tools/host/retention-batch/probe.py; no source notifications. */
@RunWith(AndroidJUnit4::class)
class RetentionExpiredBatchTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var holder: DatabaseHolder
    private lateinit var ingest: IngestRepository
    private lateinit var media: MediaDirectory
    private lateinit var retention: RetentionService

    @Before
    fun setUp() {
        wipe()
        holder = DatabaseHolder(context, KeyMaterial(context))
        ingest = IngestRepository(holder)
        media = MediaDirectory(context)
        retention = RetentionService(holder, SettingsRepository(context), media, VaultMaintenance())
    }

    @After
    fun tearDown() = runBlocking {
        holder.closeAndDeleteFiles()
        wipe()
    }

    private fun wipe() {
        File(context.filesDir, "keys").deleteRecursively()
        File(context.filesDir, "media").deleteRecursively()
        for (suffix in listOf("", "-wal", "-shm", "-journal")) {
            File(context.getDatabasePath("quietinbox.vault").path + suffix).delete()
        }
    }

    private suspend fun ready() = withTimeout(20_000) {
        holder.state.filterIsInstance<VaultState.Ready>().first()
    }

    private suspend fun insertCopy(name: String, now: Long, expires: Long?): Long {
        val snapshot = Fixtures.snapshot(
            Fixtures.bigText("Synthetic sender", name, tag = "retention-batch"),
            packageName = KnownSources.TELEGRAM, eventId = name, observedAt = now - 10_000,
        )
        ingest.journal(snapshot, "retention-test", 60_000) shouldBe true
        val batch = StandardParser().parse(snapshot)
        val identity = IdentityResolver().resolve(snapshot, batch)
        val reconciliation = Reconciler().reconcile(
            snapshot.notificationKey, batch.messages, ingest.checkpoint(identity.streamKey),
            lookupById = { null }, postedAtEpochMs = snapshot.postedAtEpochMs,
        )
        val out = ingest.commit(snapshot, batch, identity, reconciliation, "retention-test", null, mediaAllowed = false)
        val id = out.newMessageIds.single()
        val dao = holder.db().messageDao()
        dao.update(dao.get(id)!!.copy(expiresAtEpochMs = expires))
        return id
    }

    private suspend fun attachFiles(id: Long, now: Long): Long {
        media.dir.mkdirs()
        media.file("batch-$id").writeBytes(byteArrayOf(1, 2, 3))
        media.file("thumb-$id").writeBytes(byteArrayOf(4, 5))
        val db = holder.db()
        val blobId = db.mediaDao().insert(
            MediaBlobEntity(
                messageId = id, fileName = "batch-$id", thumbFileName = "thumb-$id",
                mimeType = "image/png", byteCount = 3, width = 1, height = 1,
                state = MediaState.LOCAL_COPY.name, failureReason = null, createdAtEpochMs = now,
            ),
        )
        db.messageDao().setMedia(id, MediaState.LOCAL_COPY.name, blobId)
        return blobId
    }

    @Test
    fun expiredBatchDeletesItsMediaButPreservesUnexpiredAndIndefiniteCopies() = runBlocking {
        ready()
        val now = System.currentTimeMillis()
        val expired = insertCopy("expired", now, now - 1)
        val future = insertCopy("future", now, now + 60_000)
        val indefinite = insertCopy("indefinite", now, null)
        val expiredBlob = attachFiles(expired, now)
        val futureBlob = attachFiles(future, now)

        val report = retention.runOnce(now)!!
        report.deletedMessages shouldBe 1
        val db = holder.db()
        db.messageDao().get(expired) shouldBe null
        db.mediaDao().get(expiredBlob) shouldBe null
        media.file("batch-$expired").exists() shouldBe false
        media.file("thumb-$expired").exists() shouldBe false
        db.messageDao().get(future) shouldNotBe null
        db.messageDao().get(indefinite) shouldNotBe null
        db.mediaDao().get(futureBlob) shouldNotBe null
        media.file("batch-$future").exists() shouldBe true
        val conversationId = db.messageDao().get(future)!!.conversationId
        db.conversationDao().get(conversationId)!!.messageCount shouldBe 2
        retention.runOnce(now)!!.deletedMessages shouldBe 0
        Unit
    }

    @Test
    fun retimedCopyIsReevaluatedInsteadOfUsingAnEarlierExpiredIdList() = runBlocking {
        ready()
        val now = System.currentTimeMillis()
        val id = insertCopy("retimed", now, now - 1)
        val blobId = attachFiles(id, now)
        val dao = holder.db().messageDao()
        dao.expiredIds(now, 500) shouldBe listOf(id)
        val retimed = dao.get(id)!!.copy(expiresAtEpochMs = now + 60_000)
        dao.update(retimed)

        retention.runOnce(now)!!.deletedMessages shouldBe 0
        dao.get(id) shouldBe retimed
        holder.db().mediaDao().get(blobId) shouldNotBe null
        media.file("batch-$id").exists() shouldBe true
        Unit
    }

    @Test
    fun projectionFailureRollsBackMessagesMediaAndLeavesFilesUntouched() = runBlocking {
        ready()
        val now = System.currentTimeMillis()
        val id = insertCopy("rollback", now, now - 1)
        val blobId = attachFiles(id, now)
        val db = holder.db()
        val original = db.messageDao().get(id)!!
        val conversation = db.conversationDao().get(original.conversationId)!!
        val blob = db.mediaDao().get(blobId)!!
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER retention_batch_fail BEFORE UPDATE ON conversation " +
                "BEGIN SELECT RAISE(ABORT, 'retention-batch-projection-failure'); END;",
        )
        try {
            val failure = try {
                retention.runOnce(now)
                null
            } catch (e: Exception) {
                e
            }
            failure shouldNotBe null
            generateSequence<Throwable>(failure) { it.cause }
                .any { it.message?.contains("retention-batch-projection-failure") == true } shouldBe true
            db.messageDao().get(id) shouldBe original
            db.conversationDao().get(original.conversationId) shouldBe conversation
            db.mediaDao().get(blobId) shouldBe blob
            media.file("batch-$id").exists() shouldBe true
            media.file("thumb-$id").exists() shouldBe true
        } finally {
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER IF EXISTS retention_batch_fail")
        }
        retention.runOnce(now)!!.deletedMessages shouldBe 1
        Unit
    }

    @Test
    fun overlappingSweepsNeverCountTheSameExpiredRowTwice() = runBlocking {
        ready()
        val now = System.currentTimeMillis()
        insertCopy("overlapping", now, now - 1)
        // This checks the real Room transaction/counter contract. The host probe additionally
        // forces a deletion exactly before BEGIN, so the old implementation deterministically fails.
        withTimeout(20_000) {
            coroutineScope {
                val start = CompletableDeferred<Unit>()
                val first = async(Dispatchers.IO) { start.await(); retention.runOnce(now)!! }
                val second = async(Dispatchers.IO) { start.await(); retention.runOnce(now)!! }
                start.complete(Unit)
                first.await().deletedMessages + second.await().deletedMessages shouldBe 1
            }
        }
        holder.db().messageDao().expiredIds(now, 500) shouldBe emptyList()
        Unit
    }

    @Test
    fun moreThanOneBatchReportsTheExactNumberRemoved() = runBlocking {
        ready()
        val now = System.currentTimeMillis()
        val keep = insertCopy("keep-template", now, null)
        val dao = holder.db().messageDao()
        val template = dao.get(keep)!!
        repeat(501) { i ->
            dao.insert(template.copy(
                id = 0, sourceMessageId = "batch-$i", body = "synthetic-$i",
                fingerprint = "batch-fingerprint-$i", expiresAtEpochMs = now - 1,
            ))
        }
        retention.runOnce(now)!!.deletedMessages shouldBe 501
        dao.get(keep) shouldNotBe null
        dao.forConversation(template.conversationId).map { it.id } shouldBe listOf(keep)
        holder.db().conversationDao().get(template.conversationId)!!.messageCount shouldBe 1
        retention.runOnce(now)!!.deletedMessages shouldBe 0
        Unit
    }
}
