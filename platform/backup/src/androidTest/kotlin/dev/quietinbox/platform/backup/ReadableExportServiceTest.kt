package dev.quietinbox.platform.backup

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.identity.IdentityResolver
import dev.quietinbox.core.model.GapPrecision
import dev.quietinbox.core.model.GapReason
import dev.quietinbox.core.model.KnownSources
import dev.quietinbox.core.model.NotificationSnapshot
import dev.quietinbox.core.parser.StandardParser
import dev.quietinbox.core.reconcile.Reconciler
import dev.quietinbox.core.testing.Fixtures
import dev.quietinbox.platform.crypto.KeyMaterial
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.db.GapIntervalEntity
import dev.quietinbox.platform.storage.db.VaultMaintenance
import dev.quietinbox.platform.storage.db.VaultState
import dev.quietinbox.platform.storage.repo.IngestRepository
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The copy for people to read, from a real vault: what is in it, what is not, and what it says about gaps. */
@RunWith(AndroidJUnit4::class)
class ReadableExportServiceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var holder: DatabaseHolder
    private lateinit var ingest: IngestRepository
    private lateinit var maintenance: VaultMaintenance
    private lateinit var service: ReadableExportService
    private val target = File(context.cacheDir, "readable.out")
    private val parser = StandardParser()
    private val identity = IdentityResolver()
    private val reconciler = Reconciler()

    @Before
    fun setUp() {
        wipe()
        holder = DatabaseHolder(context, KeyMaterial(context))
        ingest = IngestRepository(holder)
        maintenance = VaultMaintenance()
        service = ReadableExportService(context, holder, maintenance)
    }

    @After
    fun tearDown() = runBlocking {
        holder.closeAndDeleteFiles()
        wipe()
    }

    private fun wipe() {
        File(context.filesDir, "keys").deleteRecursively()
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(context.getDatabasePath("quietinbox.vault").path + suffix).delete()
        target.delete()
    }

    private suspend fun commit(snapshot: NotificationSnapshot, retentionMs: Long? = null): Long? {
        ingest.journal(snapshot, "gen", 60_000) shouldBe true
        val batch = parser.parse(snapshot)
        val id = identity.resolve(snapshot, batch)
        val r = reconciler.reconcile(snapshot.notificationKey, batch.messages, ingest.checkpoint(id.streamKey), lookupById = { null })
        return ingest.commit(snapshot, batch, id, r, "gen", retentionMs, mediaAllowed = false).conversationId
    }

    /** Two conversations, a copy that has expired, a gap of the first app and one of another app. */
    private suspend fun fill(): Long {
        withTimeout(20_000) { holder.state.filterIsInstance<VaultState.Ready>().first() }
        val t = 1_700_000_000_000L
        val rani = commit(Fixtures.snapshot(Fixtures.bigText("Rani", "=1+1 <b>besok</b>", tag = "t1"), packageName = KnownSources.TELEGRAM, eventId = "r1", observedAt = t))!!
        commit(Fixtures.snapshot(Fixtures.bigText("Budi", "sampai jumpa", tag = "t2"), packageName = KnownSources.WHATSAPP, eventId = "r2", observedAt = t + 1_000))
        commit(Fixtures.snapshot(Fixtures.bigText("Rani", "sudah kedaluwarsa", tag = "t1"), packageName = KnownSources.TELEGRAM, eventId = "r3", observedAt = t + 2_000), retentionMs = 1)
        for (app in listOf(KnownSources.TELEGRAM, KnownSources.WHATSAPP)) {
            holder.db().healthDao().insertGap(GapIntervalEntity(startEpochMs = t, endEpochMs = t + 60_000, reason = GapReason.PARSE_FAILED.name, precision = GapPrecision.BOUNDED.name, createdAtEpochMs = t, packageName = app))
        }
        return rani
    }

    @Test
    fun aWebPageHoldsEveryLivingCopyWithItsTextEscapedAndTheGaps(): Unit = runBlocking {
        fill()
        service.export(Uri.fromFile(target), html = true) shouldBe ReadableExportResult.Done(2)
        val page = target.readText()
        page shouldContain "=1+1 &lt;b&gt;besok&lt;/b&gt;"
        page shouldContain "sampai jumpa"
        page shouldNotContain "sudah kedaluwarsa"
        page.trimEnd().endsWith("</html>") shouldBe true
    }

    @Test
    fun oneConversationLeavesTheOthersAndTheirGapsOut(): Unit = runBlocking {
        val rani = fill()
        service.export(Uri.fromFile(target), html = false, conversationId = rani) shouldBe ReadableExportResult.Done(1)
        val table = target.readText()
        // A leading "=" would be run as a formula by a spreadsheet.
        table shouldContain "'=1+1"
        table shouldNotContain "sampai jumpa"
        table.trimEnd().lines().size shouldBe 3
    }

    /** The page is left while the destination is still taking the file, as a slow card or a cloud folder does. */
    @Test
    fun theFileIsCompleteAndItsResultIsKeptWhenWhoeverStartedItIsGone(): Unit = runBlocking {
        fill()
        val writing = CountDownLatch(1)
        val goOn = CountDownLatch(1)
        service.openOutput = { FileOutputStream(target).also { writing.countDown(); goOn.await(10, TimeUnit.SECONDS) } }
        val page = CoroutineScope(Job() + Dispatchers.IO)
        page.launch { service.start(Uri.fromFile(target), html = true) }
        withContext(Dispatchers.IO) { writing.await(10, TimeUnit.SECONDS) } shouldBe true
        service.state.value shouldBe ReadableExportState(running = true)
        // A second tap meanwhile, from another page, is not a second export.
        service.start(Uri.fromFile(File(context.cacheDir, "second.out")), html = false)

        page.cancel()
        goOn.countDown()

        withTimeout(10_000) { service.state.first { !it.running } }.result shouldBe ReadableExportResult.Done(2)
        target.readText().trimEnd().endsWith("</html>") shouldBe true
        File(context.cacheDir, "second.out").exists() shouldBe false
        service.resultShown()
        service.state.value shouldBe ReadableExportState()
    }

    @Test
    fun aGapNamesItsAppAndAnIdentityThatIsNotProvenSaysSo(): Unit = runBlocking {
        fill()
        service.export(Uri.fromFile(target), html = false) shouldBe ReadableExportResult.Done(2)
        val lines = target.readText().trimEnd().lines()
        lines.filter { "sampai jumpa" in it }.single() shouldContain context.getString(R.string.export_identity_inferred)
        for (app in listOf(KnownSources.TELEGRAM, KnownSources.WHATSAPP)) lines.count { "Possible gap" in it && app in it } shouldBe 1
    }

    @Test
    fun aResetThatRunsAndADestinationThatBreaksAreFailuresAndNeverAnEmptyFileCalledDone(): Unit = runBlocking {
        fill()
        maintenance.exclusive { service.export(Uri.fromFile(target), html = true) } shouldBe ReadableExportResult.Failed
        service.openOutput = { throw IOException("card removed") }
        service.export(Uri.fromFile(target), html = true) shouldBe ReadableExportResult.Failed
        service.openOutput = { null }
        service.export(Uri.fromFile(target), html = true) shouldBe ReadableExportResult.Failed
    }
}
