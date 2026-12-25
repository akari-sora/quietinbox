package dev.quietinbox.feature.onboarding

import android.content.Context
import android.content.pm.PackageManager
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.model.BackgroundUse
import dev.quietinbox.core.model.KnownSources
import dev.quietinbox.core.model.ListenerState
import dev.quietinbox.core.model.SourceConfiguration
import dev.quietinbox.platform.capture.BackgroundAccess
import dev.quietinbox.platform.capture.CaptureCoordinator
import dev.quietinbox.platform.capture.CaptureStatus
import dev.quietinbox.platform.capture.ListenerAccess
import dev.quietinbox.platform.capture.PolicyChangeException
import dev.quietinbox.platform.capture.SyntheticNotifications
import dev.quietinbox.platform.crypto.KeyFailure
import dev.quietinbox.platform.storage.db.VaultUnavailableException
import dev.quietinbox.platform.storage.repo.InboxRepository
import dev.quietinbox.platform.storage.repo.SourceRepository
import dev.quietinbox.platform.storage.settings.SettingsRepository
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.yield

/**
 * The onboarding capture test's verdict. Before this, the step watched the vault's *total* message
 * count, so a second run, a restored backup or a seeded demo vault reported success without having
 * captured anything; and there was no timeout, so a broken capture left it spinning for ever.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest : FunSpec({

    lateinit var captured: MutableStateFlow<Int>
    lateinit var coordinator: CaptureCoordinator
    lateinit var settings: SettingsRepository
    lateinit var sources: SourceRepository

    fun viewModel(granted: Boolean = true): OnboardingViewModel {
        val context = mockk<Context>(relaxed = true)
        val packageManager = mockk<PackageManager>(relaxed = true)
        every { context.packageManager } returns packageManager
        every { context.packageName } returns "dev.quietinbox.app"
        // No source app is installed in a unit test, so every choice is "not installed".
        every { packageManager.getApplicationInfo(any<String>(), any<Int>()) } throws PackageManager.NameNotFoundException()

        val inbox = mockk<InboxRepository>()
        captured = MutableStateFlow(0)
        every { inbox.observeCapturedSince(any(), any()) } returns captured

        val access = mockk<ListenerAccess>()
        every { access.isGranted() } returns granted

        val synthetic = mockk<SyntheticNotifications>(relaxed = true)
        every { synthetic.canPost() } returns true
        every { synthetic.postConversation(any(), any()) } returns TEST_MESSAGES

        coordinator = mockk(relaxed = true)
        settings = mockk(relaxed = true)
        sources = mockk()
        coEvery { sources.sources() } returns emptyList()
        every { coordinator.status } returns MutableStateFlow(CaptureStatus(listenerState = ListenerState.CONNECTED))

        return OnboardingViewModel(
            context = context,
            settings = settings,
            sources = sources,
            listenerAccess = access,
            synthetic = synthetic,
            coordinator = coordinator,
            inbox = inbox,
            background = mockk<BackgroundAccess> { every { use() } returns BackgroundUse.OPTIMIZED },
        )
    }

    beforeTest { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterTest { Dispatchers.resetMain() }

    test("a refused app choice leaves setup open and a retry can finish it") {
        val vm = viewModel()
        val job = launch { vm.state.collect {} }
        yield()
        vm.toggle(KnownSources.LINE)
        coEvery { coordinator.addSource(any(), any(), any(), any()) } throws PolicyChangeException.Refused(Exception())
        var completions = 0
        vm.finish { completions++ }.join()
        completions shouldBe 0
        vm.state.value.saveFailure shouldNotBe null
        vm.state.value.saving shouldBe false
        coVerify(exactly = 0) { settings.setOnboardingCompleted(true) }

        coEvery { coordinator.addSource(any(), any(), any(), any()) } returns Unit
        vm.finish { completions++ }.join()
        completions shouldBe 1
        vm.state.value.saveFailure shouldBe null
        coVerify(exactly = 1) { settings.setOnboardingCompleted(true) }
        job.cancel()
    }

    test("a policy saved but not reloaded is explained and cannot pass the notification test") {
        val vm = viewModel()
        val job = launch { vm.state.collect {} }
        yield()
        vm.toggle(KnownSources.LINE)
        coEvery { coordinator.addSource(any(), any(), any(), any()) } throws PolicyChangeException.CommittedNotReloaded(Exception())
        vm.sendTest().join()
        vm.state.value.testSent shouldBe false
        vm.state.value.saveFailure shouldBe R.string.health_policy_failed_body_reload
        job.cancel()
    }

    test("cancelling a source write does not finish setup or start the next source") {
        val vm = viewModel()
        vm.toggle(KnownSources.LINE)
        vm.toggle(KnownSources.WHATSAPP)
        coEvery { coordinator.addSource(KnownSources.LINE, any(), any(), any()) } throws CancellationException()
        val job = vm.finish { }
        job.join()
        job.isCancelled shouldBe true
        coVerify(exactly = 0) { coordinator.addSource(KnownSources.WHATSAPP, any(), any(), any()) }
        coVerify(exactly = 0) { settings.setOnboardingCompleted(true) }
    }

    test("a locked vault requires an explicit skip to reach recovery without saving the choices") {
        val vm = viewModel()
        val job = launch { vm.state.collect {} }
        yield()
        repeat(4) { vm.next() }
        vm.toggle(KnownSources.LINE)
        coEvery { sources.sources() } throws VaultUnavailableException(KeyFailure.Unavailable("test"))
        var completions = 0
        vm.finish { completions++ }.join()
        completions shouldBe 0
        vm.state.value.saveFailure shouldBe R.string.health_vault_locked
        vm.finish(skipLocked = true) { completions++ }.join()
        completions shouldBe 1
        coVerify(exactly = 1) { settings.setOnboardingCompleted(true) }
        coVerify(exactly = 0) { coordinator.addSource(any(), any(), any(), any()) }
        job.cancel()
    }

    fun configured(pkg: String) = SourceConfiguration(pkg, "Chat", true, false, null, true, 1L, null)

    test("unticking a tested app stops it before another test or Finish") {
        val vm = viewModel()
        val job = launch { vm.state.collect {} }
        yield()
        vm.toggle(KnownSources.LINE)
        vm.sendTest().join()
        vm.state.value.testSent shouldBe true
        val gate = CompletableDeferred<Unit>()
        coEvery { coordinator.setSourceEnabled(KnownSources.LINE, false) } coAnswers { gate.await() }
        vm.toggle(KnownSources.WHATSAPP)
        vm.toggle(KnownSources.LINE)
        vm.left()
        coVerify(exactly = 1) { coordinator.setSourceEnabled(KnownSources.LINE, false) }
        vm.state.value.saving shouldBe true
        vm.state.value.selected.contains(KnownSources.LINE) shouldBe true
        gate.complete(Unit)
        vm.state.value.saving shouldBe false
        coVerify(exactly = 0) { coordinator.addSource(KnownSources.WHATSAPP, any(), any(), any()) }
        coVerify(exactly = 0) { settings.setOnboardingCompleted(any()) }
        vm.state.value.selected.contains(KnownSources.LINE) shouldBe false
        job.cancel()
    }

    test("a refused switch off keeps the tested app checked and lets the user retry") {
        val vm = viewModel()
        val job = launch { vm.state.collect {} }
        yield()
        vm.toggle(KnownSources.LINE)
        vm.sendTest().join()
        coEvery { coordinator.setSourceEnabled(KnownSources.LINE, false) } throws PolicyChangeException.Refused(Exception())
        vm.toggle(KnownSources.LINE)
        vm.state.value.saveFailure shouldNotBe null
        vm.state.value.selected.contains(KnownSources.LINE) shouldBe true
        coEvery { coordinator.setSourceEnabled(KnownSources.LINE, false) } returns Unit
        vm.toggle(KnownSources.LINE)
        vm.state.value.saveFailure shouldBe null
        vm.state.value.selected.contains(KnownSources.LINE) shouldBe false
        job.cancel()
    }

    test("an app unticked after a partial save is switched off on retry") {
        val vm = viewModel()
        vm.toggle(KnownSources.LINE)
        vm.toggle(KnownSources.WHATSAPP)
        coEvery { coordinator.addSource(KnownSources.WHATSAPP, any(), any(), any()) } throws PolicyChangeException.Refused(Exception())
        vm.finish { }.join()
        coEvery { sources.sources() } returns listOf(configured(KnownSources.LINE))
        vm.toggle(KnownSources.LINE)
        coEvery { coordinator.addSource(KnownSources.WHATSAPP, any(), any(), any()) } returns Unit
        vm.finish { }.join()
        coVerify(exactly = 1) { coordinator.setSourceEnabled(KnownSources.LINE, false) }
    }

    test("after a process restart an unticked app from the test is disabled but custom apps are untouched") {
        val vm = viewModel()
        coEvery { sources.sources() } returns listOf(configured(KnownSources.LINE), configured("synthetic.custom"))
        vm.finish { }.join()
        coVerify(exactly = 1) { coordinator.setSourceEnabled(KnownSources.LINE, false) }
        coVerify(exactly = 0) { coordinator.setSourceEnabled("synthetic.custom", any()) }
    }

    test("a second tap on Finish while a source is being saved cannot start another save") {
        val vm = viewModel()
        vm.toggle(KnownSources.LINE)
        val gate = CompletableDeferred<Unit>()
        coEvery { coordinator.addSource(any(), any(), any(), any()) } coAnswers { gate.await() }
        var completions = 0
        val first = vm.finish { completions++ }
        val second = vm.finish { completions++ }
        gate.complete(Unit)
        first.join()
        second.join()
        completions shouldBe 1
        coVerify(exactly = 1) { coordinator.addSource(any(), any(), any(), any()) }
    }

    test("after it is finished the next first start begins at the first step; before that, leaving keeps the step") {
        val vm = viewModel()
        val job = launch { vm.state.collect { } }
        yield() // the collector must run before `value` follows the ViewModel
        repeat(4) { vm.next() }
        vm.sendTest()

        vm.left() // a rotation
        vm.state.value.step shouldBe 4

        vm.finish(onDone = {}).join()
        vm.left()
        vm.state.value.step shouldBe 0
        vm.state.value.testSent shouldBe false

        // The settings flow can remove the screen before the suspended write returns.
        repeat(4) { vm.next() }
        coEvery { settings.setOnboardingCompleted(true) } coAnswers { vm.left() }
        vm.finish(onDone = {}).join()
        vm.state.value.step shouldBe 0

        job.cancel()
    }

    test("a vault that already holds messages does not make the test pass") {
        val vm = viewModel()
        val job = launch { vm.state.collect { } }
        // Whatever is already in the vault, nothing has been captured *by this test* yet.
        vm.state.first().capturedMessages shouldBe 0
        vm.state.first().testSucceeded shouldBe false
        job.cancel()
    }

    test("one of three captured is not a success") {
        val vm = viewModel()
        val job = launch { vm.state.collect { } }
        vm.sendTest()
        captured.value = 1
        val s = vm.state.first()
        s.capturedMessages shouldBe 1
        s.testSucceeded shouldBe false
        job.cancel()
    }

    test("three of three is a success and is never called a failure") {
        val vm = viewModel()
        val job = launch { vm.state.collect { } }
        vm.sendTest()
        captured.value = TEST_MESSAGES
        vm.state.first().testSucceeded shouldBe true
        vm.state.first().testFailed shouldBe false
        job.cancel()
    }

    test("a capture that never arrives is reported as a failure instead of spinning for ever") {
        runTest {
            Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
            val vm = viewModel()
            val job = launch { vm.state.collect { } }
            vm.sendTest()
            vm.state.first().testFailed shouldBe false // still waiting
            advanceTimeBy(TEST_TIMEOUT_MS + 1)
            val s = vm.state.first()
            s.testFailed shouldBe true
            s.capturedMessages shouldBe 0
            job.cancel()
        }
    }

    test("a copy that arrives late is a success, not a timed-out failure") {
        runTest {
            Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
            val vm = viewModel()
            val job = launch { vm.state.collect { } }
            vm.sendTest()
            advanceTimeBy(TEST_TIMEOUT_MS + 1)
            vm.state.first().testFailed shouldBe true
            captured.value = TEST_MESSAGES
            val s = vm.state.first()
            s.testSucceeded shouldBe true
            // testFailed is defined so that a success always wins over a stale timeout.
            s.testFailed shouldBe false
            job.cancel()
        }
    }

    test("a retry cancels the earlier wait, so the first timer does not fail the second send") {
        runTest {
            Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
            val vm = viewModel()
            val job = launch { vm.state.collect { } }
            vm.sendTest()
            advanceTimeBy(TEST_TIMEOUT_MS / 2)
            vm.sendTest()
            // The first timer would have fired here; the retry must have cancelled it.
            advanceTimeBy(TEST_TIMEOUT_MS / 2 + 1)
            vm.state.first().testFailed shouldBe false
            captured.value = TEST_MESSAGES
            vm.state.first().testSucceeded shouldBe true
            job.cancel()
        }
    }

    test("choices expose verification tier as SYNTHETIC_ONLY for known adapters, never REAL_DEVICE_PASSED") {
        val vm = viewModel()
        val choices = vm.state.value.choices
        choices shouldNotBe emptyList<SourceChoice>()
        for (c in choices) {
            c.hasAdapter shouldBe true
            // RS-04: Known adapter must resolve to SYNTHETIC_ONLY, never misrepresenting real-device verification
            c.tier shouldBe dev.quietinbox.core.model.SourceVerificationTier.SYNTHETIC_ONLY
            (c.tier == dev.quietinbox.core.model.SourceVerificationTier.REAL_DEVICE_PASSED) shouldBe false
        }
    }
})
