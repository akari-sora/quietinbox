package dev.quietinbox.platform.storage.repo

import android.content.Context
import dev.quietinbox.platform.crypto.KeyFailure
import dev.quietinbox.platform.crypto.KeyMaterial
import dev.quietinbox.platform.crypto.KeyResult
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.db.VaultMaintenance
import dev.quietinbox.platform.storage.db.VaultState
import dev.quietinbox.platform.storage.db.VaultUnavailableException
import dev.quietinbox.platform.storage.retention.MediaDirectory
import dev.quietinbox.platform.storage.settings.SettingsRepository
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.nio.file.Files

/** QI-SEC-003 round-10: a reset that fails part-way names the step and still reopens the vault. */
class VaultRepositoryTest : FunSpec({

    class Harness {
        val holder: DatabaseHolder = mockk()
        val keys: KeyMaterial = mockk(relaxed = true)
        val mediaDir: MediaDirectory = mockk()
        val settings: SettingsRepository = mockk(relaxed = true)
        val maintenance = VaultMaintenance()
        val state = MutableStateFlow<VaultState>(VaultState.Ready(mockk(relaxed = true)))

        init {
            every { holder.state } returns state
            coEvery { holder.retry() } coAnswers { state.value = VaultState.Ready(mockk(relaxed = true)) }
            every { mediaDir.deleteAll() } returns true
            every { keys.anySecretExists() } returns false
            every { keys.keystoreKeyExists() } returns false
        }

        fun repo() = VaultRepository(holder, keys, mediaDir, settings, maintenance)
    }

    suspend fun withLockedVault(key: () -> KeyResult<ByteArray>, check: suspend (DatabaseHolder) -> Unit) {
        val dir = Files.createTempDirectory("vault-reset").toFile()
        try {
            val context = mockk<Context>()
            every { context.getDatabasePath(any()) } returns dir.resolve("vault")
            val holder = DatabaseHolder(context, key, emptyList())
            withTimeout(5_000) { holder.state.first { it is VaultState.Locked } }
            check(holder)
        } finally {
            dir.deleteRecursively()
        }
    }

    test("leaving Health while clearing settings finishes the reset and db answers with the lock cause") {
        val h = Harness()
        val clearing = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        var cleared = false
        coEvery { h.settings.clearAll() } coAnswers {
            clearing.complete(Unit)
            resume.await()
            cleared = true
        }
        val cause = KeyFailure.Unavailable("KeyStoreException")
        withLockedVault({ KeyResult.Failed(cause) }) { holder ->
            val vault = VaultRepository(holder, h.keys, h.mediaDir, h.settings, h.maintenance)
            withTimeout(5_000) {
                val page = launch { vault.resetAfterKeyFailure() }
                clearing.await()
                holder.state.value shouldBe VaultState.Opening
                page.cancel()
                resume.complete(Unit)
                page.join()
                holder.state.value shouldBe VaultState.Locked(cause)
                shouldThrow<VaultUnavailableException> { holder.db() }.failure shouldBe cause
                cleared shouldBe true
                h.maintenance.isActive shouldBe false
            }
        }
    }

    test("a key lookup that throws when reopening after reset leaves a lock cause") {
        val h = Harness()
        var first = true
        withLockedVault({
            if (!first) error("key store unavailable")
            first = false
            KeyResult.Failed(KeyFailure.Invalidated)
        }) { holder ->
            val vault = VaultRepository(holder, h.keys, h.mediaDir, h.settings, h.maintenance)
            vault.deleteEverything() shouldBe ResetResult.Failed("reopen")
            val failure = withTimeout(5_000) { shouldThrow<VaultUnavailableException> { holder.db() }.failure }
            holder.state.value shouldBe VaultState.Locked(failure)
            (failure is KeyFailure.Unavailable) shouldBe true
        }
    }

    test("a database file that survives deletion is reported as the failed step and the vault is reopened") {
        val h = Harness()
        coEvery { h.holder.closeAndDeleteFiles() } coAnswers { h.state.value = VaultState.Opening; false }

        h.repo().deleteEverything() shouldBe ResetResult.Failed("database")

        coVerify(exactly = 1) { h.holder.retry() }
        (h.state.value is VaultState.Ready) shouldBe true
        // Nothing after the failed step ran: keys were not destroyed for a vault that still exists.
        coVerify(exactly = 0) { h.keys.destroyAll() }
        h.maintenance.isActive shouldBe false
    }

    test("a surviving media file is the failed step; keys are kept") {
        val h = Harness()
        coEvery { h.holder.closeAndDeleteFiles() } coAnswers { h.state.value = VaultState.Opening; true }
        every { h.mediaDir.deleteAll() } returns false

        h.repo().deleteEverything() shouldBe ResetResult.Failed("media")
        coVerify(exactly = 0) { h.keys.destroyAll() }
        (h.state.value is VaultState.Ready) shouldBe true
    }

    test("the happy path destroys keys, clears settings and reports done") {
        val h = Harness()
        coEvery { h.holder.closeAndDeleteFiles() } coAnswers { h.state.value = VaultState.Opening; true }

        h.repo().deleteEverything() shouldBe ResetResult.Done
        coVerify(exactly = 1) { h.keys.destroyAll() }
        coVerify(exactly = 1) { h.settings.clearAll() }
        coVerify(exactly = 1) { h.holder.retry() }
    }
})
