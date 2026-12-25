package dev.quietinbox.feature.inbox

import androidx.lifecycle.SavedStateHandle
import dev.quietinbox.core.model.SourceConfiguration
import dev.quietinbox.platform.capture.CaptureCoordinator
import dev.quietinbox.platform.capture.CaptureStatus
import dev.quietinbox.platform.capture.ListenerAccess
import dev.quietinbox.platform.crypto.KeyFailure
import dev.quietinbox.platform.storage.db.VaultState
import dev.quietinbox.platform.storage.repo.HealthRepository
import dev.quietinbox.platform.storage.repo.InboxCounts
import dev.quietinbox.platform.storage.repo.InboxRepository
import dev.quietinbox.platform.storage.repo.SourceRepository
import dev.quietinbox.platform.storage.repo.VaultRepository
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout

/** "Is it saving?" on the inbox: which apps count, and what happens when the answer cannot be read. */
class InboxViewModelTest : FunSpec({
    beforeSpec { Dispatchers.setMain(Dispatchers.Unconfined) }
    afterSpec { Dispatchers.resetMain() }

    fun source(name: String, enabled: Boolean, paused: Boolean) = mockk<SourceConfiguration>(relaxed = true) {
        every { packageName } returns name
        every { this@mockk.enabled } returns enabled
        every { this@mockk.paused } returns paused
    }

    fun viewModel(sources: Flow<List<SourceConfiguration>>, lastSaved: Flow<Long?>): InboxViewModel {
        val inbox = mockk<InboxRepository> {
            every { observeConversations(any(), any()) } returns flowOf(emptyList())
            every { observePackagesWithData() } returns flowOf(emptyList())
            every { observeCounts() } returns flowOf(InboxCounts(0, 0, 0, 0))
            every { observeLastSavedAt() } returns lastSaved
        }
        return InboxViewModel(
            inbox = inbox,
            health = mockk<HealthRepository> { every { observeGaps(any()) } returns flowOf(emptyList()) },
            coordinator = mockk<CaptureCoordinator> { every { status } returns MutableStateFlow(CaptureStatus()) },
            synthetic = mockk(relaxed = true),
            listenerAccess = mockk<ListenerAccess> { every { isGranted() } returns true },
            saved = SavedStateHandle(),
            sources = mockk<SourceRepository> { every { observeSources() } returns sources },
            vault = mockk<VaultRepository> { every { state } returns MutableStateFlow<VaultState>(VaultState.Opening) },
        )
    }

    test("only apps that are on and not paused can be saving") {
        val sources = listOf(source("a", enabled = true, paused = false), source("b", enabled = true, paused = true), source("c", enabled = false, paused = false))
        val state = withTimeout(5_000) { viewModel(flowOf(sources), flowOf(1_234L)).state.first { !it.loading } }
        state.activeSources shouldBe 1
        state.lastSavedAtEpochMs shouldBe 1_234L
    }

    test("a read that fails claims nothing: neither that no app is chosen nor when the last copy came") {
        val state = withTimeout(5_000) { viewModel(flow { error("vault") }, flow { error("vault") }).state.first { !it.loading } }
        state.activeSources shouldBe null
        state.lastSavedAtEpochMs shouldBe null
    }

    test("an app that is chosen and paused is not the same as no app") {
        suspend fun state(vararg list: SourceConfiguration) = withTimeout(5_000) { viewModel(flowOf(list.toList()), flowOf(null)).state.first { !it.loading } }
        state(source("a", enabled = true, paused = true), source("b", enabled = false, paused = false)).let {
            it.activeSources shouldBe 0
            it.onlyPausedSources shouldBe true
        }
        state(source("b", enabled = false, paused = false)).onlyPausedSources shouldBe false
        state(source("a", enabled = true, paused = true), source("c", enabled = true, paused = false)).onlyPausedSources shouldBe false
    }

    test("a vault that does not open leaves no endless loading: the inbox says it is locked") {
        val silent = MutableSharedFlow<Nothing>()
        val inbox = mockk<InboxRepository> {
            every { observeConversations(any(), any()) } returns silent
            every { observePackagesWithData() } returns silent
            every { observeCounts() } returns silent
            every { observeLastSavedAt() } returns silent
        }
        val vm = InboxViewModel(
            inbox = inbox,
            health = mockk<HealthRepository> { every { observeGaps(any()) } returns silent },
            coordinator = mockk<CaptureCoordinator> { every { status } returns MutableStateFlow(CaptureStatus()) },
            synthetic = mockk(relaxed = true),
            listenerAccess = mockk<ListenerAccess> { every { isGranted() } returns true },
            saved = SavedStateHandle(),
            sources = mockk<SourceRepository> { every { observeSources() } returns silent },
            vault = mockk<VaultRepository> { every { state } returns MutableStateFlow<VaultState>(VaultState.Locked(KeyFailure.Unavailable("keystore"))) },
        )
        val state = withTimeout(5_000) { vm.state.first { !it.loading } }
        state.vaultLocked shouldBe true
        state.activeSources shouldBe null
        state.onlyPausedSources shouldBe false
    }

    test("a row headed by a name does not repeat it before the message") {
        previewLine("Rani", "Rani", "sampai jumpa") shouldBe "\u2068sampai jumpa\u2069"
        // Each part is isolated, or the full stop of an English message ends up in front of it in Arabic.
        previewLine("العائلة", "Rani", "See you.") shouldBe "\u2068Rani\u2069: \u2068See you.\u2069"
        // No caption is different from no visible message. Do not claim the file was copied.
        previewLine("Alice", "Alice", "") shouldBe "\u2068📎\u2069"
        previewLine("Group", "Alice", "") shouldBe "\u2068Alice\u2069: \u2068📎\u2069"
        previewLine(null, null, null) shouldBe ""
    }
})
