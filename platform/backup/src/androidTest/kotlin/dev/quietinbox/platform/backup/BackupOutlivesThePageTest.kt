package dev.quietinbox.platform.backup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.identity.IdentityResolver
import dev.quietinbox.core.model.BuildInfo
import dev.quietinbox.core.model.KnownSources
import dev.quietinbox.core.parser.StandardParser
import dev.quietinbox.core.reconcile.Reconciler
import dev.quietinbox.core.testing.Fixtures
import dev.quietinbox.feature.settings.ReminderScheduling
import dev.quietinbox.feature.settings.SettingsViewModel
import dev.quietinbox.platform.crypto.BlobCipher
import dev.quietinbox.platform.crypto.KeyMaterial
import dev.quietinbox.platform.crypto.KeyResult
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.db.VaultMaintenance
import dev.quietinbox.platform.storage.db.VaultState
import dev.quietinbox.platform.storage.repo.DemoDataRepository
import dev.quietinbox.platform.storage.repo.IngestRepository
import dev.quietinbox.platform.storage.repo.VaultRepository
import dev.quietinbox.platform.storage.retention.MediaDirectory
import dev.quietinbox.platform.storage.retention.RetentionService
import dev.quietinbox.platform.storage.settings.ScreenLock
import dev.quietinbox.platform.storage.settings.SettingsRepository
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * A backup and a restore end where they should although the page they were started from is gone,
 * which is what a tap on another tab and the app lock do; and what is left behind when they do not.
 */
@RunWith(AndroidJUnit4::class)
class BackupOutlivesThePageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var keys: KeyMaterial
    private lateinit var holder: DatabaseHolder
    private lateinit var ingest: IngestRepository
    private lateinit var mediaDir: MediaDirectory
    private lateinit var settings: SettingsRepository
    private lateinit var maintenance: VaultMaintenance
    private lateinit var service: BackupService
    private lateinit var page: ViewModelStore
    private lateinit var vm: SettingsViewModel
    private lateinit var recoveryKey: String
    private val target = File(context.cacheDir, "outlives.qibk")
    private val stranded = File(context.cacheDir, "backup-stranded.qibk")

    /** The user's document takes its first bytes, then nothing until this is opened. */
    private val slow = CountDownLatch(1)
    private val writing = CompletableDeferred<Unit>()

    /** An export that is stopped closes its document, also while the last write to it still hangs. */
    private val stopped = CompletableDeferred<Unit>()

    /** A cloud folder that was asked something and does not answer until the test has ended. */
    private val hanging = CountDownLatch(1)
    private val asked = CompletableDeferred<Unit>()

    @Before
    fun setUp(): Unit = runBlocking {
        wipe()
        keys = KeyMaterial(context)
        holder = DatabaseHolder(context, keys)
        ingest = IngestRepository(holder)
        mediaDir = MediaDirectory(context)
        settings = SettingsRepository(context)
        maintenance = VaultMaintenance()
        withTimeout(20_000) { holder.state.filterIsInstance<VaultState.Ready>().first() }
        stranded.writeText("left by a process that was killed")
        service = BackupService(context, holder, keys, BlobCipher(keys), mediaDir, settings, maintenance)
        recoveryKey = service.recoveryKeyText().shouldBeInstanceOf<KeyResult.Ok<String>>().value
        openPage()
    }

    @After
    fun tearDown(): Unit = runBlocking {
        slow.countDown()
        hanging.countDown()
        service.abort()
        holder.closeAndDeleteFiles()
        wipe()
    }

    private fun wipe() {
        File(context.filesDir, "keys").deleteRecursively()
        File(context.filesDir, "media").deleteRecursively()
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(context.getDatabasePath("quietinbox.vault").path + suffix).delete()
        target.delete()
        stagedFiles().forEach { it.delete() }
    }

    private fun stagedFiles() = context.cacheDir.listFiles { f -> f.name.startsWith("backup-") && f.name.endsWith(".qibk") }.orEmpty().toList()

    /** As Navigation 3 does it: the page's view model lives in a store that is cleared with the page. */
    private fun openPage() {
        page = ViewModelStore()
        vm = ViewModelProvider(
            page,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(
                    context, settings, service, ReadableExportService(context, holder, maintenance),
                    VaultRepository(holder, keys, mediaDir, settings, maintenance),
                    object : ReminderScheduling { override fun reschedule() {} },
                    DemoDataRepository(holder, context), ScreenLock(context),
                    RetentionService(holder, settings, mediaDir, maintenance), BuildInfo(debug = true, flavor = "test"),
                ) as T
            },
        )[SettingsViewModel::class.java]
    }

    private fun leavePage() = InstrumentationRegistry.getInstrumentation().runOnMainSync { page.clear() }

    private suspend fun saveOne() {
        val snapshot = Fixtures.snapshot(Fixtures.bigText("Alice", "keep", tag = "t1"), packageName = KnownSources.TELEGRAM, eventId = "s-outlives", observedAt = 1_700_000_000_000L)
        ingest.journal(snapshot, "gen", 60_000) shouldBe true
        val batch = StandardParser().parse(snapshot)
        val id = IdentityResolver().resolve(snapshot, batch)
        val reconciled = Reconciler().reconcile(snapshot.notificationKey, batch.messages, ingest.checkpoint(id.streamKey), lookupById = { null })
        ingest.commit(snapshot, batch, id, reconciled, "gen", null, mediaAllowed = false)
    }

    private fun neverAnswers(): Boolean {
        asked.complete(Unit)
        return hanging.await(60, TimeUnit.SECONDS)
    }

    private suspend fun messages() = holder.db().messageDao().exportPage(0L, 10, System.currentTimeMillis()).size
    private suspend fun result(): BackupResult = withTimeout(30_000) { service.state.first { it.running == null && it.result != null }.result!! }

    private fun slowTarget() {
        service.openOutput = {
            val file = FileOutputStream(target)
            object : OutputStream() {
                override fun write(b: Int) = write(byteArrayOf(b.toByte()))
                override fun write(b: ByteArray, off: Int, len: Int) {
                    file.write(b, off, len)
                    file.flush()
                    writing.complete(Unit)
                    if (!slow.await(20, TimeUnit.SECONDS)) throw java.io.IOException("the test never went on")
                }
                override fun close() {
                    file.close()
                    stopped.complete(Unit)
                }
            }
        }
    }

    @Test
    fun anExportGoesOnWithoutItsPageAndEndsInAFileThatRestores(): Unit = runBlocking {
        saveOne()
        slowTarget()
        vm.export(Uri.fromFile(target))
        withTimeout(20_000) { writing.await() }
        leavePage()
        service.state.value.running shouldBe BackupOperation.EXPORT
        slow.countDown()
        result().shouldBeInstanceOf<BackupResult.Ok>().counts.messages shouldBe 1
        // It stays until somebody has shown it: the app may be locked at this moment.
        service.state.value.result.shouldBeInstanceOf<BackupResult.Ok>()

        holder.closeAndDeleteFiles() shouldBe true
        holder.retry()
        messages() shouldBe 0
        openPage()
        vm.import(Uri.fromFile(target), recoveryKey)
        leavePage()
        result().shouldBeInstanceOf<BackupResult.Ok>().counts.messages shouldBe 1
        messages() shouldBe 1
        service.resultShown()
        service.state.value shouldBe BackupState()
    }

    @Test
    fun aStoppedExportTakesItsIncompleteDocumentAwayWhenItWasEmptyBefore(): Unit = runBlocking {
        slowTarget()
        service.isEmpty = { true }
        service.deleteDocument = { target.delete() }
        vm.export(Uri.fromFile(target))
        withTimeout(20_000) { writing.await() }
        (target.length() > 0) shouldBe true
        vm.abortBackup()
        slow.countDown()
        result().shouldBeInstanceOf<BackupResult.Failed>().run {
            reason shouldBe BackupResult.Reason.EXPORT_ABORTED
            fileLeft shouldBe false
        }
        target.exists() shouldBe false
    }

    @Test
    fun aDocumentThatHeldSomethingIsNeverDeletedAndTheUserIsToldItIsIncomplete(): Unit = runBlocking {
        slowTarget()
        service.isEmpty = { false }
        service.deleteDocument = { throw AssertionError("must not be deleted") }
        vm.export(Uri.fromFile(target))
        withTimeout(20_000) { writing.await() }
        vm.abortBackup()
        slow.countDown()
        result().shouldBeInstanceOf<BackupResult.Failed>().fileLeft shouldBe true
        target.exists() shouldBe true
    }

    @Test
    fun deletingAllDataStopsTheExportAndLeavesNothingStaged(): Unit = runBlocking {
        saveOne()
        slowTarget()
        vm.export(Uri.fromFile(target))
        withTimeout(20_000) { writing.await() }
        val done = CompletableDeferred<Unit>()
        vm.deleteEverything { done.complete(Unit) }
        // The document hangs; the deletion must not wait for it longer than for its closing.
        withTimeout(20_000) { done.await() }
        result().shouldBeInstanceOf<BackupResult.Failed>().reason shouldBe BackupResult.Reason.EXPORT_ABORTED
        stagedFiles() shouldBe emptyList()
        messages() shouldBe 0
    }

    @Test
    fun deletingAllDataDoesNotWaitForAFolderThatDoesNotSayWhetherTheDocumentIsEmpty(): Unit = runBlocking {
        saveOne()
        service.isEmpty = { neverAnswers() }
        vm.export(Uri.fromFile(target))
        withTimeout(20_000) { asked.await() }
        val done = CompletableDeferred<Unit>()
        vm.deleteEverything { done.complete(Unit) }
        withTimeout(20_000) { done.await() }
        result().shouldBeInstanceOf<BackupResult.Failed>().reason shouldBe BackupResult.Reason.EXPORT_ABORTED
        messages() shouldBe 0
    }

    @Test
    fun deletingAllDataDoesNotWaitForAFolderThatDoesNotDeleteTheIncompleteDocument(): Unit = runBlocking {
        saveOne()
        slowTarget()
        service.isEmpty = { true }
        service.deleteDocument = { neverAnswers() }
        vm.export(Uri.fromFile(target))
        withTimeout(20_000) { writing.await() }
        val done = CompletableDeferred<Unit>()
        vm.deleteEverything { done.complete(Unit) }
        // Not before the export was stopped: it would come to its end, and nothing would be left to delete.
        withTimeout(20_000) { stopped.await() }
        slow.countDown()
        withTimeout(20_000) { asked.await() }
        withTimeout(20_000) { done.await() }
        result().shouldBeInstanceOf<BackupResult.Failed>().fileLeft shouldBe true
        messages() shouldBe 0
    }

    @Test
    fun aLateDeletionBlocksOnlyItsOwnDocumentUntilItFinishes(): Unit = runBlocking {
        val uri = Uri.fromFile(target)
        val other = File(context.cacheDir, "other.qibk")
        val deleted = CompletableDeferred<Boolean>()
        target.createNewFile()
        service.isEmpty = { it == uri && target.length() == 0L }
        service.openOutput = { null }
        service.deleteDocument = {
            neverAnswers()
            target.delete().also { removed -> deleted.complete(removed) }
        }
        try {
            vm.export(uri)
            withTimeout(20_000) { asked.await() }
            result().shouldBeInstanceOf<BackupResult.Failed>().fileLeft shouldBe true
            service.openOutput = { FileOutputStream(if (it == uri) target else other) }
            vm.export(uri)
            result().shouldBeInstanceOf<BackupResult.Failed>().run {
                reason shouldBe BackupResult.Reason.IO
                detail shouldBe "write slot"
            }
            target.length() shouldBe 0L
            vm.export(Uri.fromFile(other))
            result().shouldBeInstanceOf<BackupResult.Ok>()
            hanging.countDown()
            withTimeout(5_000) {
                deleted.await() shouldBe true
                // The provider signals just before returning to the service.
                do {
                    vm.export(uri)
                    val retry = result()
                    if (retry is BackupResult.Ok) break
                    retry.shouldBeInstanceOf<BackupResult.Failed>().detail shouldBe "write slot"
                    delay(10)
                } while (true)
            }
            (target.length() > 0L) shouldBe true
            (other.length() > 0L) shouldBe true
        } finally {
            hanging.countDown()
            other.delete()
        }
    }

    @Test
    fun whatAKilledProcessHadStagedIsGoneBeforeTheNextExport(): Unit = runBlocking {
        service.openOutput = { FileOutputStream(target) }
        vm.export(Uri.fromFile(target))
        result().shouldBeInstanceOf<BackupResult.Ok>()
        stranded.exists() shouldBe false
    }

    @Test
    fun aFileThatIsTooLargeToRestoreIsWrittenAndSaysSo(): Unit = runBlocking {
        saveOne()
        service.openOutput = { FileOutputStream(target) }
        service.newMeter = { BackupMeter(maxRecords = 1) }
        vm.export(Uri.fromFile(target))
        result().shouldBeInstanceOf<BackupResult.Ok>().run {
            restorable shouldBe false
            counts.messages shouldBe 1
        }
    }
}
