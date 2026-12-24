package dev.quietinbox.platform.storage.repo

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class RisesSettledTest : FunSpec({
    test("what is there from the start is shown at once") {
        runTest {
            val at = ArrayList<Pair<Int, Long>>()
            flow { emit(3) }.risesSettled(2_000).collect { at += it to testScheduler.currentTime }
            at shouldBe listOf(3 to 0L)
        }
    }

    test("a summary whose chat follows is never shown as a loss") {
        runTest { flow { emit(0); delay(500); emit(1); delay(40); emit(0); delay(9_000) }.risesSettled(2_000).toList() shouldBe listOf(0) }
    }

    test("a loss that stays is shown, and a fall does not wait") {
        runTest {
            val at = ArrayList<Pair<Int, Long>>()
            flow { emit(0); delay(500); emit(1); delay(9_500); emit(0) }.risesSettled(2_000).collect { at += it to testScheduler.currentTime }
            at shouldBe listOf(0 to 0L, 1 to 2_500L, 0 to 10_000L)
        }
    }
})
