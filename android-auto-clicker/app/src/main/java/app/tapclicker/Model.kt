package app.tapclicker

/** One spot on the screen. x/y are the top-left of its on-screen marker. */
data class Target(
    var x: Int,
    var y: Int,
    var delayMs: Long = DEFAULT_DELAY_MS,
    var holdMs: Long = DEFAULT_HOLD_MS,
) {
    companion object {
        const val DEFAULT_DELAY_MS = 500L
        const val DEFAULT_HOLD_MS = 40L
        const val MIN_DELAY_MS = 10L
        const val MIN_HOLD_MS = 1L
        const val MAX_HOLD_MS = 60_000L
    }
}

enum class StopMode { FOREVER, CYCLES, MINUTES }

data class StopRule(
    val mode: StopMode = StopMode.FOREVER,
    val cycles: Int = 10,
    val minutes: Int = 5,
)

data class Config(
    val targets: MutableList<Target> = mutableListOf(),
    var stop: StopRule = StopRule(),
) {
    /** Plain-text format so it needs no JSON library and is easy to test. */
    fun serialize(): String = buildString {
        append("v1|${stop.mode}|${stop.cycles}|${stop.minutes}")
        for (t in targets) append("\n${t.x},${t.y},${t.delayMs},${t.holdMs}")
    }

    companion object {
        fun parse(text: String?): Config {
            if (text.isNullOrBlank()) return Config()
            val lines = text.lines().filter { it.isNotBlank() }
            val head = lines.first().split("|")
            if (head.size != 4 || head[0] != "v1") return Config()
            val stop = StopRule(
                mode = runCatching { StopMode.valueOf(head[1]) }.getOrDefault(StopMode.FOREVER),
                cycles = head[2].toIntOrNull()?.coerceAtLeast(1) ?: 10,
                minutes = head[3].toIntOrNull()?.coerceAtLeast(1) ?: 5,
            )
            val targets = lines.drop(1).mapNotNull { line ->
                val p = line.split(",").map { it.trim().toLongOrNull() }
                if (p.size != 4 || p.any { it == null }) return@mapNotNull null
                Target(
                    x = p[0]!!.toInt(),
                    y = p[1]!!.toInt(),
                    delayMs = p[2]!!.coerceAtLeast(Target.MIN_DELAY_MS),
                    holdMs = p[3]!!.coerceIn(Target.MIN_HOLD_MS, Target.MAX_HOLD_MS),
                )
            }
            return Config(targets.toMutableList(), stop)
        }
    }
}
