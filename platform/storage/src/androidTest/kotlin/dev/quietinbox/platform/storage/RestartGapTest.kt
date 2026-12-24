package dev.quietinbox.platform.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.model.GapPrecision
import dev.quietinbox.core.model.GapReason
import dev.quietinbox.platform.crypto.KeyMaterial
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.repo.HealthRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** One death of the process is one "restarted" gap, not one for every reconnect after it. */
@RunWith(AndroidJUnit4::class)
class RestartGapTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var holder: DatabaseHolder
    private lateinit var health: HealthRepository

    @Before
    fun setUp() {
        wipe()
        holder = DatabaseHolder(context, KeyMaterial(context))
        health = HealthRepository(holder)
    }

    @After
    fun tearDown(): Unit = runBlocking {
        holder.closeAndDeleteFiles()
        wipe()
    }

    private fun wipe() {
        File(context.filesDir, "keys").deleteRecursively()
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(context.getDatabasePath("quietinbox.vault").path + suffix).delete()
    }

    @Test
    fun theDeadSessionIsNoticedOnceAndTheNewestGapStaysTheRealOne(): Unit = runBlocking {
        health.startSession("g1", "dead", 1_000)
        // The new process: connected, then three more starts in it (reconnect, resume, restore).
        var session = health.startSession("g2", "new", 5_000)
        for ((end, start) in listOf(9_000L to 9_300L, 12_000L to 12_500L)) {
            health.endSession(session, end, "PAUSED")
            session = health.startSession("g-$start", "new", start)
        }
        health.endSession(session, 20_000, "DISCONNECTED")
        health.openGap(20_000, GapReason.LISTENER_DISCONNECTED, GapPrecision.EXACT, 20_000)
        health.startSession("g5", "new", 21_000)
        health.closeOpenGaps(21_000, GapReason.LISTENER_DISCONNECTED)

        val gaps = health.observeGaps(50).first()
        gaps.count { it.reason == GapReason.PROCESS_RESTART } shouldBe 1
        gaps.first().let { it.reason to (it.startEpochMs to it.endEpochMs) } shouldBe (GapReason.LISTENER_DISCONNECTED to (20_000L to 21_000L))
    }

    @Test
    fun theSessionOfADeadProcessIsRemovedWithTheOthers(): Unit = runBlocking {
        health.startSession("g1", "dead", 1_000)
        val live = health.startSession("g2", "new", 5_000)
        holder.db().healthDao().deleteSessionsBefore(10_000) shouldBe 1
        health.observeSessions().first().map { it.id } shouldBe listOf(live)
    }
}
