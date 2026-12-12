package app.tapclicker

/** A resolved tap: screen coordinates of the spot's centre plus its timing. */
data class TapStep(val x: Float, val y: Float, val holdMs: Long, val intervalMs: Long)

interface Tapper {
    /**
     * Press at (x, y) for holdMs, then call onDone exactly once: landed is false
     * when the system cancelled or refused the tap (e.g. the user touched the screen).
     */
    fun tap(x: Float, y: Float, holdMs: Long, onDone: (landed: Boolean) -> Unit)
}

interface Scheduler {
    fun schedule(delayMs: Long, block: () -> Unit)
    fun cancelAll()
}

/**
 * Every spot runs on its own timer: it is tapped every intervalMs, independent
 * of the others. Only one tap can happen at a time, so when a spot comes due
 * while another is pressing, it goes next. If several are due together, the
 * one that has waited longest goes first, and on a tie the one with the
 * longest interval (the rarer tap) wins.
 *
 * All spots are tapped once at start, rarest first.
 */
class SequenceRunner(
    private val steps: List<TapStep>,
    private val rule: StopRule,
    private val tapper: Tapper,
    private val scheduler: Scheduler,
    private val clock: () -> Long,
    private val onTap: (index: Int, total: Long) -> Unit = { _, _ -> },
    private val onFinished: () -> Unit = {},
) {
    companion object {
        /** How long to wait before re-trying a tap the system cancelled. */
        const val RETRY_MS = 100L
    }

    var running = false
        private set
    var tapsDone = 0L
        private set

    private var nextDue = LongArray(0)
    private var startedAt = 0L
    private var generation = 0

    fun start() {
        if (running || steps.isEmpty()) return
        running = true
        generation++
        tapsDone = 0
        startedAt = clock()
        nextDue = LongArray(steps.size) { startedAt }
        tick(generation)
    }

    fun stop() {
        if (!running) return
        running = false
        generation++
        scheduler.cancelAll()
        onFinished()
    }

    private fun deadline(): Long? =
        if (rule.mode == StopMode.MINUTES) startedAt + rule.minutes * 60_000L else null

    private fun limitReached(now: Long): Boolean = when (rule.mode) {
        StopMode.FOREVER -> false
        StopMode.TAPS -> tapsDone >= rule.taps
        StopMode.MINUTES -> now >= deadline()!!
    }

    /** Index of the spot that should be tapped next. */
    private fun pickNext(): Int {
        var best = 0
        for (i in 1 until steps.size) {
            val earlier = nextDue[i] < nextDue[best]
            val tieButRarer = nextDue[i] == nextDue[best] && steps[i].intervalMs > steps[best].intervalMs
            if (earlier || tieButRarer) best = i
        }
        return best
    }

    private fun tick(gen: Int) {
        if (gen != generation || !running) return
        val now = clock()
        if (limitReached(now)) {
            stop()
            return
        }
        val i = pickNext()
        if (nextDue[i] > now) {
            // Nothing due yet: sleep until the next spot (or the time limit).
            var wake = nextDue[i]
            deadline()?.let { if (it < wake) wake = it }
            scheduler.schedule(wake - now) { tick(gen) }
            return
        }
        val s = steps[i]
        tapper.tap(s.x, s.y, s.holdMs) { landed ->
            if (gen != generation) return@tap
            if (!landed) {
                // The system dropped this tap. Leave the spot due so it is tried
                // again shortly, instead of silently skipping a whole interval.
                scheduler.schedule(RETRY_MS) { tick(gen) }
                return@tap
            }
            tapsDone++
            onTap(i, tapsDone)
            // Keep each spot on its own steady beat; if it fell behind while
            // others were tapping, it is simply due again right away.
            val after = clock()
            nextDue[i] = (nextDue[i] + s.intervalMs).coerceAtLeast(after)
            tick(gen)
        }
    }
}
