package dev.quietinbox.platform.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.identity.IdentityResolver
import dev.quietinbox.core.model.KnownSources
import dev.quietinbox.core.parser.StandardParser
import dev.quietinbox.core.reconcile.Reconciler
import dev.quietinbox.core.testing.Fixtures
import dev.quietinbox.platform.crypto.KeyMaterial
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.db.SourceConfigurationEntity
import dev.quietinbox.platform.storage.db.VaultMaintenance
import dev.quietinbox.platform.storage.repo.IngestRepository
import dev.quietinbox.platform.storage.retention.MediaDirectory
import dev.quietinbox.platform.storage.retention.RetentionService
import dev.quietinbox.platform.storage.settings.SettingsRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** "Keep copies for N days" is about the copies that are already here, not only about those to come. */
@RunWith(AndroidJUnit4::class)
class RetentionPeriodTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val settings = SettingsRepository(context)
    private lateinit var holder: DatabaseHolder
    private lateinit var retention: RetentionService
    private val maintenance = VaultMaintenance()

    @Before
    fun setUp(): Unit = runBlocking {
        wipe()
        settings.clearAll()
        holder = DatabaseHolder(context, KeyMaterial(context))
        retention = RetentionService(holder, settings, MediaDirectory(context), maintenance)
    }

    @After
    fun tearDown(): Unit = runBlocking {
        holder.closeAndDeleteFiles()
        settings.clearAll()
        wipe()
    }

    private fun wipe() {
        File(context.filesDir, "keys").deleteRecursively()
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(context.getDatabasePath("quietinbox.vault").path + suffix).delete()
    }

    /** A copy saved [age] days ago that ends [left] days from now; null: never. */
    private suspend fun copy(name: String, age: Int, left: Int?, app: String = KnownSources.TELEGRAM, eventId: String = name): Long {
        val ingest = IngestRepository(holder)
        val snapshot = Fixtures.snapshot(Fixtures.bigText("Sender", name, tag = name), packageName = app, eventId = name, observedAt = NOW - age * DAY)
        val batch = StandardParser().parse(snapshot)
        val id = IdentityResolver().resolve(snapshot, batch)
        val reconciled = Reconciler().reconcile(snapshot.notificationKey, batch.messages, null, { null }, snapshot.postedAtEpochMs)
        val row = ingest.commit(snapshot, batch, id, reconciled, "gen", null, mediaAllowed = false).newMessageIds.single()
        val dao = holder.db().messageDao()
        dao.update(dao.get(row)!!.copy(expiresAtEpochMs = left?.let { NOW + it * DAY }, eventId = eventId))
        return row
    }

    /** Days a copy still has; null when it has no end, and "gone" when it was deleted. */
    private suspend fun left(id: Long): Any? = holder.db().messageDao().get(id).let { row ->
        if (row == null) "gone" else row.expiresAtEpochMs?.let { (it - NOW) / DAY }
    }

    @Test
    fun aLongerPeriodReachesTheCopiesAlreadySavedAndNeverShortensOne(): Unit = runBlocking {
        settings.setRetentionDays(30)
        val old = copy("old", age = 25, left = 5)
        val endless = copy("endless", age = 25, left = null)
        val restored = copy("restored", age = 400, left = 30, eventId = "restore:1")

        retention.changePeriod(365, NOW) shouldBe true

        settings.current().retentionDays shouldBe 365
        left(old) shouldBe 340L
        left(endless) shouldBe null
        left(restored) shouldBe 30L
    }

    @Test
    fun aShorterPeriodSaysHowManyCopiesGoAndEndsThemOnlyWhenItIsApplied(): Unit = runBlocking {
        settings.setRetentionDays(365)
        val old = copy("old", age = 40, left = 325)
        val young = copy("young", age = 2, left = 363)
        val endless = copy("endless", age = 40, left = null)
        val restored = copy("restored", age = 400, left = 300, eventId = "restore:1")

        // The number for the question. Refused, nothing is written.
        retention.wouldDelete(7, NOW) shouldBe 1
        settings.current().retentionDays shouldBe 365
        listOf(old, young, endless, restored).map { left(it) } shouldBe listOf(325L, 363L, null, 300L)

        retention.changePeriod(7, NOW) shouldBe true
        settings.current().retentionDays shouldBe 7
        listOf(old, young, endless, restored).map { left(it) } shouldBe listOf("gone", 5L, null, 7L)
        retention.wouldDelete(7, NOW) shouldBe 0
    }

    @Test
    fun anAppWithAPeriodOfItsOwnKeepsIt(): Unit = runBlocking {
        settings.setRetentionDays(365)
        holder.db().sourceDao().upsert(SourceConfigurationEntity(KnownSources.WHATSAPP, "WhatsApp", true, false, 90, true, 1, null))
        val own = copy("own", age = 40, left = 50, app = KnownSources.WHATSAPP)
        retention.wouldDelete(7, NOW) shouldBe 0
        retention.changePeriod(7, NOW)
        retention.changePeriod(365, NOW)
        left(own) shouldBe 50L
    }

    /** What releases up to 0.1.5 left behind: a longer period that no saved copy ever got. */
    @Test
    fun theFirstSweepAfterTheUpdateLengthensBeforeItDeletesAndOnlyOnce(): Unit = runBlocking {
        settings.setRetentionDays(365)
        val lost = copy("would be deleted now", age = 31, left = -1)
        retention.runOnce(NOW)
        left(lost) shouldBe 334L
        settings.retentionApplied() shouldBe 365
        // Once: what is shortened by hand afterwards stays as it is.
        val dao = holder.db().messageDao()
        dao.update(dao.get(lost)!!.copy(expiresAtEpochMs = NOW + DAY))
        retention.runOnce(NOW)
        left(lost) shouldBe 1L
    }

    /** ... and a shorter one that kept the old copies: said, and ended only on demand. */
    @Test
    fun copiesThatOutliveThePeriodAreShownAndNeverShortenedUnasked(): Unit = runBlocking {
        settings.setRetentionDays(7)
        val old = copy("old", age = 40, left = 325)
        retention.runOnce(NOW)
        left(old) shouldBe 325L
        retention.observeOutliving { NOW }.first() shouldBe 1
        retention.changePeriod(7, NOW)
        left(old) shouldBe "gone"
        retention.observeOutliving { NOW }.first() shouldBe 0
    }

    @Test
    fun whileAResetOrARestoreRunsNothingIsChanged(): Unit = runBlocking {
        settings.setRetentionDays(30)
        val old = copy("old", age = 25, left = 5)
        maintenance.exclusive { retention.changePeriod(365, NOW) shouldBe false }
        settings.current().retentionDays shouldBe 30
        left(old) shouldBe 5L
    }

    private companion object {
        const val DAY = 86_400_000L
        const val NOW = 1_800_000_000_000L
    }
}
