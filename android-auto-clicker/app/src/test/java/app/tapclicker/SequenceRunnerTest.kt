package app.tapclicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs everything on a fake clock so the tests are instant and exact. */
private class FakeWorld : Tapper, Scheduler {
    var now = 0L
    val taps = mutableListOf<Pair<Float, Long>>() // x, time of tap
    private val queue = mutableListOf<Pair<Long, () -> Unit>>()

    override fun tap(x: Float, y: Float, holdMs: Long, onDone: () -> Unit) {
        taps += x to now
        schedule(holdMs, onDone)
    }

    override fun schedule(delayMs: Long, block: () -> Unit) {
        queue += (now + delayMs) to block
    }

    override fun cancelAll() = queue.clear()

    fun runUntil(limit: Long) {
        while (queue.isNotEmpty()) {
            val next = queue.minByOrNull { it.first }!!
            if (next.first > limit) return
            queue.remove(next)
            now = next.first
            next.second()
        }
    }
}

class SequenceRunnerTest {
    private val steps = listOf(
        TapStep(1f, 0f, holdMs = 10, delayMs = 100),
        TapStep(2f, 0f, holdMs = 10, delayMs = 300),
    )

    private fun runner(w: FakeWorld, rule: StopRule, done: () -> Unit = {}) =
        SequenceRunner(steps, rule, w, w, { w.now }, onFinished = done)

    @Test
    fun tapsInOrderUsingEachSpotsOwnDelay() {
        val w = FakeWorld()
        runner(w, StopRule(StopMode.FOREVER)).start()
        w.runUntil(900)
        // tap1 @0, hold 10 + delay 100 -> tap2 @110, hold 10 + delay 300 -> tap1 @420 ...
        assertEquals(listOf(1f to 0L, 2f to 110L, 1f to 420L, 2f to 530L, 1f to 840L), w.taps)
    }

    @Test
    fun stopsAfterRequestedCycles() {
        val w = FakeWorld()
        var finished = false
        val r = runner(w, StopRule(StopMode.CYCLES, cycles = 3)) { finished = true }
        r.start()
        w.runUntil(Long.MAX_VALUE)
        assertEquals(6, w.taps.size)
        assertEquals(3, r.cycle)
        assertTrue(finished)
        assertFalse(r.running)
    }

    @Test
    fun stopsAfterRequestedMinutes() {
        val w = FakeWorld()
        val r = runner(w, StopRule(StopMode.MINUTES, minutes = 1))
        r.start()
        w.runUntil(Long.MAX_VALUE)
        assertFalse(r.running)
        assertTrue(w.taps.last().second < 60_000)
        assertTrue(w.now >= 60_000)
    }

    @Test
    fun manualStopEndsImmediatelyAndIgnoresLateCallbacks() {
        val w = FakeWorld()
        var finishedCount = 0
        val r = runner(w, StopRule(StopMode.FOREVER)) { finishedCount++ }
        r.start()
        w.runUntil(50)
        r.stop()
        r.stop()
        w.runUntil(10_000)
        assertEquals(1, w.taps.size)
        assertEquals(1, finishedCount)
    }

    @Test
    fun emptyListDoesNothing() {
        val w = FakeWorld()
        val r = SequenceRunner(emptyList(), StopRule(), w, w, { w.now })
        r.start()
        assertFalse(r.running)
        assertTrue(w.taps.isEmpty())
    }
}
