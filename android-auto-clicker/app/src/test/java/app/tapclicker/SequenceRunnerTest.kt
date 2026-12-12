package app.tapclicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs everything on a fake clock so the tests are instant and exact. */
private class FakeWorld : Tapper, Scheduler {
    var now = 0L
    val taps = mutableListOf<Pair<Float, Long>>() // spot id (x), time of tap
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

    fun tapsOf(id: Float) = taps.filter { it.first == id }.map { it.second }
}

class SequenceRunnerTest {
    private fun step(id: Int, intervalMs: Long, holdMs: Long = 10) = TapStep(id.toFloat(), 0f, holdMs, intervalMs)

    private fun runner(w: FakeWorld, steps: List<TapStep>, rule: StopRule = StopRule(), done: () -> Unit = {}) =
        SequenceRunner(steps, rule, w, w, { w.now }, onFinished = done)

    @Test
    fun eachSpotKeepsItsOwnBeat() {
        val w = FakeWorld()
        // 1 every second, 2 every 5 s, 3 every 4 s
        runner(w, listOf(step(1, 1_000), step(2, 5_000), step(3, 4_000))).start()
        w.runUntil(10_500)

        // Rarer spots don't slow spot 1 down: it still taps about once a second.
        assertEquals(11, w.tapsOf(1f).size)
        assertEquals(listOf(0L, 5_000L, 10_000L), w.tapsOf(2f))
        assertEquals(listOf(10L, 4_000L, 8_000L), w.tapsOf(3f))
    }

    @Test
    fun startTapsEverySpotOnceRarestFirst() {
        val w = FakeWorld()
        runner(w, listOf(step(1, 1_000), step(2, 5_000), step(3, 4_000))).start()
        w.runUntil(100)
        assertEquals(listOf(2f to 0L, 3f to 10L, 1f to 20L), w.taps)
    }

    @Test
    fun rareSpotCutsInWhenDueThenFastSpotResumes() {
        val w = FakeWorld()
        runner(w, listOf(step(1, 1_000), step(2, 5_000))).start()
        w.runUntil(6_500)
        // At 5 s both are due; spot 2 goes first, spot 1 right after its press.
        val around5s = w.taps.filter { it.second in 4_500..6_500 }
        assertEquals(listOf(2f to 5_000L, 1f to 5_010L, 1f to 6_000L), around5s)
    }

    @Test
    fun fastSpotDoesNotStarveSlowOne() {
        val w = FakeWorld()
        // Spot 1 wants to tap faster than a press even lasts.
        runner(w, listOf(step(1, 10, holdMs = 50), step(2, 1_000))).start()
        w.runUntil(5_100)
        assertEquals(6, w.tapsOf(2f).size)
        // Each tap of spot 2 lands on its own 1 s beat, at most one press (50 ms) late.
        assertTrue(w.tapsOf(2f).toString(), w.tapsOf(2f).withIndex().all { (k, t) -> t - k * 1_000L in 0..50 })
    }

    @Test
    fun stopsAfterRequestedTaps() {
        val w = FakeWorld()
        var finished = false
        val r = runner(w, listOf(step(1, 100), step(2, 300)), StopRule(StopMode.TAPS, taps = 7)) { finished = true }
        r.start()
        w.runUntil(Long.MAX_VALUE)
        assertEquals(7, w.taps.size)
        assertTrue(finished)
        assertFalse(r.running)
    }

    @Test
    fun stopsOnTimeEvenWhileWaitingForARareSpot() {
        val w = FakeWorld()
        var finished = false
        val r = runner(w, listOf(step(1, 10 * 60_000L)), StopRule(StopMode.MINUTES, minutes = 1)) { finished = true }
        r.start()
        w.runUntil(Long.MAX_VALUE)
        assertTrue(finished)
        assertEquals(60_000L, w.now)
        assertEquals(1, w.taps.size)
    }

    @Test
    fun manualStopEndsImmediatelyAndIgnoresLateCallbacks() {
        val w = FakeWorld()
        var finishedCount = 0
        val r = runner(w, listOf(step(1, 100))) { finishedCount++ }
        r.start()
        w.runUntil(5)
        r.stop()
        r.stop()
        w.runUntil(10_000)
        assertEquals(1, w.taps.size)
        assertEquals(1, finishedCount)
    }

    @Test
    fun emptyListDoesNothing() {
        val w = FakeWorld()
        val r = runner(w, emptyList())
        r.start()
        assertFalse(r.running)
        assertTrue(w.taps.isEmpty())
    }
}
