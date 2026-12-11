package app.tapclicker

/** A resolved tap: screen coordinates of the spot's centre plus its timing. */
data class TapStep(val x: Float, val y: Float, val holdMs: Long, val delayMs: Long)

interface Tapper {
    /** Press at (x, y) for holdMs, then call onDone exactly once. */
    fun tap(x: Float, y: Float, holdMs: Long, onDone: () -> Unit)
}

interface Scheduler {
    fun schedule(delayMs: Long, block: () -> Unit)
    fun cancelAll()
}

/**
 * Taps each step in order (1, 2, 3, then back to 1), waiting each step's own
 * delay after its tap, until the stop rule is met or stop() is called.
 */
class SequenceRunner(
    private val steps: List<TapStep>,
    private val rule: StopRule,
    private val tapper: Tapper,
    private val scheduler: Scheduler,
    private val clock: () -> Long,
    private val onStep: (index: Int, cycle: Int) -> Unit = { _, _ -> },
    private val onFinished: () -> Unit = {},
) {
    var running = false
        private set
    var cycle = 0
        private set
    var tapsDone = 0L
        private set

    private var index = 0
    private var startedAt = 0L
    private var generation = 0

    fun start() {
        if (running || steps.isEmpty()) return
        running = true
        generation++
        index = 0
        cycle = 0
        tapsDone = 0
        startedAt = clock()
        step(generation)
    }

    fun stop() {
        if (!running) return
        running = false
        generation++
        scheduler.cancelAll()
        onFinished()
    }

    private fun limitReached(): Boolean = when (rule.mode) {
        StopMode.FOREVER -> false
        StopMode.CYCLES -> cycle >= rule.cycles
        StopMode.MINUTES -> clock() - startedAt >= rule.minutes * 60_000L
    }

    private fun step(gen: Int) {
        if (gen != generation || !running) return
        if (limitReached()) {
            stop()
            return
        }
        val s = steps[index]
        onStep(index, cycle)
        tapper.tap(s.x, s.y, s.holdMs) {
            if (gen != generation) return@tap
            tapsDone++
            index++
            if (index == steps.size) {
                index = 0
                cycle++
            }
            scheduler.schedule(s.delayMs) { step(gen) }
        }
    }
}
