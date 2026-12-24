package dev.quietinbox.platform.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.quietinbox.platform.crypto.KeyFailure
import dev.quietinbox.platform.crypto.KeyResult
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.db.QuietInboxDatabase
import dev.quietinbox.platform.storage.db.VaultProblem
import dev.quietinbox.platform.storage.db.VaultState
import dev.quietinbox.platform.storage.db.problem
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** The vault opens again by itself, on a real encrypted file. */
@RunWith(AndroidJUnit4::class)
class VaultRetryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val waits = listOf(20L, 20L, 20L, 20L)
    private val key = ByteArray(32) { it.toByte() }
    private val failed = KeyResult.Failed(KeyFailure.Unavailable("KeyStoreException"))

    @Before
    @After
    fun wipe() {
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(context.getDatabasePath(QuietInboxDatabase.FILE_NAME).path + suffix).delete()
    }

    @Test
    fun aKeyStoreThatFailsTwiceEndsInAnOpenVaultWithoutATap(): Unit = runBlocking {
        val tries = AtomicInteger()
        val holder = DatabaseHolder(context, { if (tries.incrementAndGet() <= 2) failed else KeyResult.Ok(key) }, waits)
        withTimeout(20_000) { holder.state.filterIsInstance<VaultState.Ready>().first() }
        tries.get() shouldBe 3
        holder.closeAndDeleteFiles()
        Unit
    }

    @Test
    fun aFailureThatStaysIsLeftAloneAndTheListenerMayTryOnceMore(): Unit = runBlocking {
        val tries = AtomicInteger()
        val holder = DatabaseHolder(context, { tries.incrementAndGet(); failed }, waits)
        withTimeout(20_000) { while (tries.get() < 5) delay(10) }
        delay(300)
        tries.get() shouldBe 5
        holder.retryIfItMayPass()
        tries.get() shouldBe 6
        delay(300)
        tries.get() shouldBe 6
    }

    /**
     * A reset that is held open between deleting the files and destroying the keys, while the timer goes
     * on. A vault opened there has the old key: after the next start nobody can read it.
     */
    @Test
    fun aTimedRetryThatFallsIntoAResetOpensNothing(): Unit = runBlocking { duringAReset { } }

    @Test
    fun neitherDoesATapOrTheListener(): Unit = runBlocking {
        duringAReset(emptyList()) {
            it.retryIfLocked()
            it.retryIfItMayPass()
        }
    }

    private suspend fun duringAReset(waits: List<Long> = List(20) { 100L }, meanwhile: suspend (DatabaseHolder) -> Unit) {
        val answer = AtomicReference<KeyResult<ByteArray>>(failed)
        val holder = DatabaseHolder(context, { answer.get() }, waits)
        withTimeout(20_000) { holder.state.filterIsInstance<VaultState.Locked>().first() }
        holder.closeAndDeleteFiles() shouldBe true
        // The key store answers again, and the old key is still there.
        answer.set(KeyResult.Ok(key))
        meanwhile(holder)
        withTimeoutOrNull(2_000) { holder.state.first { it !is VaultState.Opening } } shouldBe null
        context.getDatabasePath(QuietInboxDatabase.FILE_NAME).exists() shouldBe false

        val fresh = ByteArray(32) { 9 }
        answer.set(KeyResult.Ok(fresh))
        holder.retry()
        holder.db().close()
        val nextStart = DatabaseHolder(context, { KeyResult.Ok(fresh) }, emptyList())
        withTimeout(20_000) { nextStart.db() }.close()
    }

    @Test
    fun aFileThatDoesNotFitTheKeyIsCalledThat(): Unit = runBlocking {
        val first = DatabaseHolder(context, { KeyResult.Ok(key) }, waits)
        withTimeout(20_000) { first.state.filterIsInstance<VaultState.Ready>().first() }.db.close()
        val other = DatabaseHolder(context, { KeyResult.Ok(ByteArray(32) { 7 }) }, emptyList())
        val locked = withTimeout(20_000) { other.state.filterIsInstance<VaultState.Locked>().first() }
        locked.failure.problem shouldBe VaultProblem.NOT_A_DATABASE
        context.getDatabasePath(QuietInboxDatabase.FILE_NAME).exists() shouldBe true
    }
}
