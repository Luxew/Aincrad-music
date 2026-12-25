package com.stash.core.common.source

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SourceGateTest {

    private fun TestScope.gate(interval: Long = 1_100L, failures: Int = 3) =
        SourceGate("test", interval, failures, firstPauseMs = 60_000L, maxPauseMs = 200_000L, now = { currentTime })

    @Test fun `ten requests at once leave one by one, never two within a second`() = runTest {
        val gate = gate()
        val starts = mutableListOf<Long>()
        repeat(10) { launch { if (gate.turn()) starts += currentTime } }
        advanceTimeBy(60_000L)

        assertThat(starts).hasSize(10)
        assertThat(starts.first()).isEqualTo(0L)
        assertThat(starts.zipWithNext { a, b -> b - a }.min()).isAtLeast(1_000L)
    }

    @Test fun `a request cancelled while waiting leaves its turn to the next`() = runTest {
        val gate = gate()
        gate.turn()
        val given = launch { gate.turn() }
        runCurrent()
        given.cancelAndJoin()

        assertThat(gate.turn()).isTrue()
        assertThat(currentTime).isEqualTo(1_100L)
    }

    @Test fun `failures in a row pause it, and an answer in between starts the count again`() = runTest {
        val gate = gate(interval = 0L)
        repeat(2) { gate.failed() }
        gate.answered()
        repeat(2) { gate.failed() }
        assertThat(gate.turn()).isTrue()

        gate.failed()
        assertThat(gate.turn()).isFalse()
        assertThat(gate.pausedForMs()).isEqualTo(60_000L)
    }

    @Test fun `after a pause one more failure doubles it, up to the longest`() = runTest {
        val gate = gate(interval = 0L)
        repeat(3) { gate.failed() }
        val pauses = mutableListOf<Long>()
        repeat(3) {
            pauses += gate.pausedForMs()
            advanceTimeBy(gate.pausedForMs())
            assertThat(gate.turn()).isTrue()
            gate.failed()
        }
        pauses += gate.pausedForMs()

        assertThat(pauses).containsExactly(60_000L, 120_000L, 200_000L, 200_000L).inOrder()
    }

    @Test fun `an answer after a pause goes back to normal`() = runTest {
        val gate = gate(interval = 0L)
        repeat(3) { gate.failed() }
        advanceTimeBy(60_000L)
        gate.answered()

        repeat(2) { gate.failed() }
        assertThat(gate.turn()).isTrue()
    }

    @Test fun `too many requests pauses it at once, for as long as it asks`() = runTest {
        val gate = gate(interval = 0L)
        gate.refused(askedToWaitMs = 90_000L)
        assertThat(gate.pausedForMs()).isEqualTo(90_000L)

        advanceTimeBy(90_000L)
        gate.answered()
        gate.refused()
        assertThat(gate.pausedForMs()).isEqualTo(60_000L)
    }

    @Test fun `requests already on their way when the pause began don't make it longer`() = runTest {
        val gate = gate(interval = 0L)
        repeat(3) { gate.failed() }
        advanceTimeBy(10_000L)
        repeat(5) { gate.failed() }
        gate.refused()

        assertThat(gate.pausedForMs()).isEqualTo(50_000L)
        advanceTimeBy(50_000L)
        gate.failed()
        assertThat(gate.pausedForMs()).isEqualTo(120_000L)
    }

    @Test fun `a request waiting its turn isn't sent when the one before it paused the source`() = runTest {
        val gate = gate()
        gate.turn()
        var sent: Boolean? = null
        launch { sent = gate.turn() }
        runCurrent()
        gate.refused()
        advanceTimeBy(2_000L)

        assertThat(sent).isFalse()
    }
}
