package dev.quietinbox.platform.storage.db

import dev.quietinbox.platform.crypto.KeyFailure
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class VaultProblemTest : FunSpec({
    val ready = VaultState.Ready(mockk())
    fun locked(failure: KeyFailure) = VaultState.Locked(failure)
    val passing = locked(KeyFailure.Unavailable("KeyStoreException"))

    test("two failures that pass end in an open vault without a tap") {
        runTest {
            val answers = ArrayDeque(listOf(passing, passing, ready))
            openUntilReady(RETRY_AFTER_MS) { answers.removeFirst() }
            answers.size shouldBe 0
            currentTime shouldBe 15_000L
        }
    }

    test("a failure that never passes is left alone after the fourth new try") {
        runTest {
            var tries = 0
            openUntilReady(RETRY_AFTER_MS) { tries++; passing }
            tries shouldBe 5
            currentTime shouldBe 75_000L
        }
    }

    test("a lost or damaged key is not tried again") {
        for (failure in listOf(KeyFailure.Invalidated, KeyFailure.Tampered)) runTest {
            var tries = 0
            openUntilReady(RETRY_AFTER_MS) { tries++; locked(failure) }
            tries shouldBe 1
            currentTime shouldBe 0L
        }
    }

    test("a new try that finds a reset at work is the last one") {
        runTest {
            var tries = 0
            openUntilReady(RETRY_AFTER_MS, again = { tries++; VaultState.Opening }) { passing }
            tries shouldBe 1
            currentTime shouldBe 5_000L
        }
    }

    test("every failure is told apart by what the user can do about it") {
        KeyFailure.Invalidated.problem shouldBe VaultProblem.KEY_INVALID
        KeyFailure.Tampered.problem shouldBe VaultProblem.KEY_UNREADABLE
        KeyFailure.Unavailable("KeyStoreException").problem shouldBe VaultProblem.KEY_STORE_UNAVAILABLE
        KeyFailure.Unavailable("read:FileNotFoundException").problem shouldBe VaultProblem.KEY_STORE_UNAVAILABLE
        KeyFailure.Unavailable("open:SQLiteFullException").problem shouldBe VaultProblem.NOT_OPENED
        KeyFailure.Unavailable("open:UnsatisfiedLinkError").problem shouldBe VaultProblem.NOT_OPENED
        KeyFailure.Unavailable("open:SQLiteNotADatabaseException").problem shouldBe VaultProblem.NOT_A_DATABASE
    }
})
