package app.tapclicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs everything on a fake clock so the tests are instant and exact. */
private class FakeWorld : Tapper, Scheduler {
    var now = 0L
    val taps = mutableListOf<Pair<Float, Long>>() // spot id (x), time of tap that landed
    val attempts = mutableListOf<Pair<Float, Long>>() // every try, including cancelled ones
    /** Spot ids whose next tap the system will cancel (e.g. the user touched the screen). */
    val cancelNext = mutableListOf<Float>()
    private val queue = mutableListOf<Pair<Long, () -> Unit>>()

    override fun tap(x: Float, y: Float, holdMs: Long, onDone: (landed: Boolean) -> Unit) {
        attempts += x to now
        val landed = !cancelNext.remove(x)
        if (landed) taps += x to now
        schedule(holdMs) { onDone(landed) }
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
    fun cancelledRareTapIsRetriedInsteadOfWaitingAFullInterval() {
        val w = FakeWorld()
        runner(w, listOf(step(1, 1_000), step(2, 5 * 60_000L))).start()
        w.runUntil(5 * 60_000L - 1)
        w.cancelNext += 2f // spot 2's 5-minute tap gets cancelled
        w.runUntil(5 * 60_000L + 1_000)
        assertEquals(listOf(0L, 5 * 60_000L), w.attempts.filter { it.first == 2f }.map { it.second }.take(2))
        val landed = w.tapsOf(2f)
        assertEquals(2, landed.size)
        assertTrue("retried at ${landed[1]}", landed[1] in 5 * 60_000L + 1..5 * 60_000L + 300)
    }

    @Test
    fun cancelledTapsAreNotCountedTowardTheTapLimit() {
        val w = FakeWorld()
        w.cancelNext += listOf(1f, 1f)
        runner(w, listOf(step(1, 100)), StopRule(StopMode.TAPS, taps = 3)).start()
        w.runUntil(Long.MAX_VALUE)
        assertEquals(3, w.taps.size)
        assertEquals(5, w.attempts.size)
    }

    @Test
    fun repeatedPressesComeInABurstWithNothingElseInBetween() {
        val w = FakeWorld()
        val skill = TapStep(2f, 0f, holdMs = 10, intervalMs = 5_000, repeat = 3, repeatGapMs = 300)
        runner(w, listOf(step(1, 1_000), skill)).start()
        w.runUntil(6_000)
        assertEquals(listOf(0L, 310L, 620L, 5_000L, 5_310L, 5_620L), w.tapsOf(2f))
        assertTrue(w.taps.filter { it.second in 5_000..5_620 }.all { it.first == 2f })
        assertEquals(5_630L, w.tapsOf(1f).first { it > 5_000 })
    }

    @Test
    fun castingTimePausesEveryOtherSpot() {
        val w = FakeWorld()
        val skill = TapStep(2f, 0f, holdMs = 10, intervalMs = 5_000, castMs = 2_000)
        runner(w, listOf(step(1, 1_000), skill)).start()
        w.runUntil(8_500)
        // Skill at 5000, cast until 7010; spot 1 resumes then, with no double tap.
        assertEquals(listOf(7_010L, 8_010L), w.tapsOf(1f).filter { it > 5_000 })
    }

    @Test
    fun cancelledPressInABurstIsRetriedAndStillCountsToThree() {
        val w = FakeWorld()
        val skill = TapStep(2f, 0f, holdMs = 10, intervalMs = 5_000, repeat = 3, repeatGapMs = 300)
        runner(w, listOf(step(1, 1_000), skill)).start()
        w.runUntil(4_999)
        w.cancelNext += 2f
        w.runUntil(6_000)
        assertEquals(3, w.tapsOf(2f).count { it >= 5_000 })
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
