package app.tapclicker

/** One spot on the screen. x/y are the top-left of its on-screen marker. */
data class Target(
    var x: Int,
    var y: Int,
    /** Tap this spot every intervalMs, on its own timer. */
    var intervalMs: Long = DEFAULT_INTERVAL_MS,
    var holdMs: Long = DEFAULT_HOLD_MS,
    /** Presses each time it comes due, repeatGapMs apart. */
    var repeat: Int = 1,
    var repeatGapMs: Long = DEFAULT_REPEAT_GAP_MS,
    /** After its last press, every other target waits this long (skill casting time). */
    var castMs: Long = 0,
) {
    companion object {
        const val DEFAULT_INTERVAL_MS = 1_000L
        const val DEFAULT_HOLD_MS = 40L
        const val MIN_INTERVAL_MS = 10L
        const val MIN_HOLD_MS = 1L
        const val MAX_HOLD_MS = 60_000L
        const val DEFAULT_REPEAT_GAP_MS = 300L
        const val MAX_REPEAT = 20
    }
}

enum class StopMode { FOREVER, TAPS, MINUTES }

data class StopRule(
    val mode: StopMode = StopMode.FOREVER,
    val taps: Int = 100,
    val minutes: Int = 5,
)

data class Config(
    val targets: MutableList<Target> = mutableListOf(),
    var stop: StopRule = StopRule(),
) {
    /** Plain-text format so it needs no JSON library and is easy to test. */
    fun serialize(): String = buildString {
        append("v1|${stop.mode}|${stop.taps}|${stop.minutes}")
        for (t in targets) append("\n${t.x},${t.y},${t.intervalMs},${t.holdMs},${t.repeat},${t.repeatGapMs},${t.castMs}")
    }

    companion object {
        fun parse(text: String?): Config {
            if (text.isNullOrBlank()) return Config()
            val lines = text.lines().filter { it.isNotBlank() }
            val head = lines.first().split("|")
            if (head.size != 4 || head[0] != "v1") return Config()
            val stop = StopRule(
                mode = runCatching { StopMode.valueOf(head[1]) }.getOrDefault(StopMode.FOREVER),
                taps = head[2].toIntOrNull()?.coerceAtLeast(1) ?: 100,
                minutes = head[3].toIntOrNull()?.coerceAtLeast(1) ?: 5,
            )
            val targets = lines.drop(1).mapNotNull { line ->
                val p = line.split(",").map { it.trim().toLongOrNull() }
                // 4 fields: saved by older versions; 7: with repeat and casting time.
                if ((p.size != 4 && p.size != 7) || p.any { it == null }) return@mapNotNull null
                Target(
                    x = p[0]!!.toInt(),
                    y = p[1]!!.toInt(),
                    intervalMs = p[2]!!.coerceAtLeast(Target.MIN_INTERVAL_MS),
                    holdMs = p[3]!!.coerceIn(Target.MIN_HOLD_MS, Target.MAX_HOLD_MS),
                    repeat = (p.getOrNull(4) ?: 1L).toInt().coerceIn(1, Target.MAX_REPEAT),
                    repeatGapMs = (p.getOrNull(5) ?: Target.DEFAULT_REPEAT_GAP_MS).coerceAtLeast(0),
                    castMs = (p.getOrNull(6) ?: 0L).coerceAtLeast(0),
                )
            }
            return Config(targets.toMutableList(), stop)
        }
    }
}

/** Units offered when setting how often a target taps. */
enum class TimeUnitChoice(val label: String, val ms: Long) {
    MILLIS("ms", 1),
    SECONDS("segundo", 1_000),
    MINUTES("minuto", 60_000);

    /** Parses what the user typed (decimals allowed, e.g. "1.5") into milliseconds. */
    fun toMs(text: String): Long? {
        val v = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        if (v <= 0 || v.isNaN() || v.isInfinite()) return null
        return Math.round(v * ms)
    }

    /** Shows ms in this unit without needless decimals: 1500 ms -> "1.5" seconds. */
    fun format(valueMs: Long): String {
        val v = valueMs.toDouble() / ms
        return if (v == Math.floor(v)) v.toLong().toString()
        else "%.3f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')
    }

    companion object {
        fun bestFor(valueMs: Long): TimeUnitChoice = when {
            valueMs >= 60_000 && valueMs % 60_000 == 0L -> MINUTES
            valueMs >= 1_000 && valueMs % 100 == 0L -> SECONDS
            else -> MILLIS
        }
    }
}

/** Short label for a marker, e.g. 250 -> "250ms", 1500 -> "1.5s", 300000 -> "5m", 270000 -> "4m30s". */
fun formatInterval(ms: Long): String = when {
    ms < 1_000 -> "${ms}ms"
    ms < 60_000 -> TimeUnitChoice.SECONDS.format(ms) + "s"
    else -> {
        val m = ms / 60_000
        val s = (ms % 60_000) / 1_000
        if (s == 0L) "${m}m" else "${m}m${s}s"
    }
}
