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

/**
 * The first start after a release that kept the global pause in memory (up to 0.1.5): the vault is
 * all there is to tell a pause that still stands from one that an earlier restart already lost.
 */
@RunWith(AndroidJUnit4::class)
class PauseLeftBehindTest {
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
    fun tearDown() = runBlocking {
        holder.closeAndDeleteFiles()
        wipe()
    }

    private fun wipe() {
        File(context.filesDir, "keys").deleteRecursively()
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(context.getDatabasePath("quietinbox.vault").path + suffix).delete()
    }

    /** Capture from 1,000 in process "old", paused at 5,000. */
    private suspend fun pausedByOldProcess() {
        val session = health.startSession("g1", "old", 1_000)
        health.endSession(session, 5_000, "PAUSED")
        health.openGap(5_000, GapReason.PAUSED_BY_USER, GapPrecision.EXACT, 5_000)
    }

    private suspend fun pauseEnds() = holder.db().healthDao().observeGaps(100).first().map { it.endEpochMs }

    @Test
    fun aPauseWithNothingAfterItStillStands(): Unit = runBlocking {
        pausedByOldProcess()
        // The new process connected before the question was asked: its own session proves nothing.
        health.startSession("g2", "new", 9_000)
        health.pauseLeftBehind("new") shouldBe true
        pauseEnds() shouldBe listOf(null)
    }

    @Test
    fun aPauseThatAnEarlierRestartLostEndsWhereCaptureWentOn(): Unit = runBlocking {
        pausedByOldProcess()
        health.startSession("g2", "between", 7_000)
        health.pauseLeftBehind("new") shouldBe false
        pauseEnds() shouldBe listOf(7_000L)
    }

    @Test
    fun aReconnectInsideThePausingProcessDidNotEndThePause(): Unit = runBlocking {
        pausedByOldProcess()
        health.startSession("g2", "old", 6_000)
        health.pauseLeftBehind("new") shouldBe true
        pauseEnds() shouldBe listOf(null)
    }

    @Test
    fun withoutAPauseThereIsNothingToRestore(): Unit = runBlocking {
        health.startSession("g1", "old", 1_000)
        health.pauseLeftBehind("new") shouldBe false
    }
}
