package app.tapclicker

/** A resolved tap: screen coordinates of the spot's centre plus its timing. */
data class TapStep(
    val x: Float,
    val y: Float,
    val holdMs: Long,
    val intervalMs: Long,
    /** How many presses each time it comes due (e.g. 3 to make sure a skill fires). */
    val repeat: Int = 1,
    /** Wait between those presses. */
    val repeatGapMs: Long = 0,
    /** After the last press, no other spot taps for this long (skill casting time). */
    val castMs: Long = 0,
)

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
 * A spot with repeat > 1 is pressed that many times in a row (repeatGapMs
 * apart) with nothing else in between. A spot with castMs > 0 then holds
 * every other spot for that long, so the skill's cast is not interrupted.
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
    /** Spot whose presses are in progress, or -1. */
    private var burstIndex = -1
    private var burstLeft = 0
    /** No spot taps before this time (a skill is casting). */
    private var lockedUntil = 0L
    private var generation = 0

    fun start() {
        if (running || steps.isEmpty()) return
        running = true
        generation++
        tapsDone = 0
        startedAt = clock()
        nextDue = LongArray(steps.size) { startedAt }
        burstIndex = -1
        burstLeft = 0
        lockedUntil = 0L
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

    private fun sleepUntil(gen: Int, now: Long, time: Long) {
        var wake = time
        deadline()?.let { if (it < wake) wake = it }
        scheduler.schedule(wake - now) { tick(gen) }
    }

    private fun tick(gen: Int) {
        if (gen != generation || !running) return
        val now = clock()
        if (limitReached(now)) {
            stop()
            return
        }
        if (burstIndex >= 0) {
            press(gen, burstIndex)
            return
        }
        if (now < lockedUntil) {
            sleepUntil(gen, now, lockedUntil)
            return
        }
        val i = pickNext()
        if (nextDue[i] > now) {
            // Nothing due yet: sleep until the next spot (or the time limit).
            sleepUntil(gen, now, nextDue[i])
            return
        }
        burstIndex = i
        burstLeft = steps[i].repeat.coerceAtLeast(1)
        press(gen, i)
    }

    private fun press(gen: Int, i: Int) {
        val s = steps[i]
        val start = clock()
        tapper.tap(s.x, s.y, s.holdMs) { landed ->
            if (gen != generation) return@tap
            if (!landed) {
                // The system dropped this press. Try it again shortly instead of
                // silently skipping it; it still counts toward the repeats.
                scheduler.schedule(RETRY_MS) { tick(gen) }
                return@tap
            }
            tapsDone++
            onTap(i, tapsDone)
            val after = clock()
            if (--burstLeft > 0) {
                scheduler.schedule(s.repeatGapMs) { tick(gen) }
                return@tap
            }
            burstIndex = -1
            lockedUntil = after + s.castMs
            // Keep each spot on its own steady beat. If it fell far behind (others
            // were pressing or casting), restart its beat from this press rather
            // than firing again straight away to catch up.
            val onBeat = nextDue[i] + s.intervalMs
            nextDue[i] = if (onBeat >= after) onBeat else maxOf(start + s.intervalMs, after)
            tick(gen)
        }
    }
}
