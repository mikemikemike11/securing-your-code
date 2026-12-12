package app.tapclicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigTest {
    @Test
    fun roundTrips() {
        val c = Config(
            mutableListOf(Target(10, 20, 250, 30), Target(300, 400, 300_000, 500, repeat = 3, repeatGapMs = 400, castMs = 2_500)),
            StopRule(StopMode.TAPS, taps = 7, minutes = 3),
        )
        assertEquals(c, Config.parse(c.serialize()))
    }

    @Test
    fun badInputGivesEmptyDefaults() {
        for (text in listOf(null, "", "garbage", "v9|FOREVER|1|1")) {
            val c = Config.parse(text)
            assertTrue(c.targets.isEmpty())
            assertEquals(StopRule(), c.stop)
        }
    }

    @Test
    fun skipsBrokenTargetLinesAndClampsValues() {
        val c = Config.parse("v1|NOPE|0|-5\n1,2,3\n5,6,0,0\nx,1,1,1")
        assertEquals(StopRule(StopMode.FOREVER, taps = 1, minutes = 1), c.stop)
        assertEquals(listOf(Target(5, 6, Target.MIN_INTERVAL_MS, Target.MIN_HOLD_MS)), c.targets)
    }
}

class TimeUnitTest {
    @Test
    fun parsesTypedValuesIntoMillis() {
        assertEquals(300_000L, TimeUnitChoice.MINUTES.toMs("5"))
        assertEquals(1_500L, TimeUnitChoice.SECONDS.toMs("1.5"))
        assertEquals(1_500L, TimeUnitChoice.SECONDS.toMs("1,5"))
        assertEquals(250L, TimeUnitChoice.MILLIS.toMs("250"))
        assertEquals(null, TimeUnitChoice.SECONDS.toMs(""))
        assertEquals(null, TimeUnitChoice.SECONDS.toMs("0"))
    }

    @Test
    fun picksReadableUnitAndFormat() {
        assertEquals(TimeUnitChoice.MINUTES, TimeUnitChoice.bestFor(300_000))
        assertEquals(TimeUnitChoice.SECONDS, TimeUnitChoice.bestFor(1_000))
        assertEquals(TimeUnitChoice.SECONDS, TimeUnitChoice.bestFor(270_000))
        assertEquals(TimeUnitChoice.MILLIS, TimeUnitChoice.bestFor(250))
        assertEquals("1.5", TimeUnitChoice.SECONDS.format(1_500))
        assertEquals("270", TimeUnitChoice.SECONDS.format(270_000))
    }

    @Test
    fun markerLabels() {
        assertEquals("250ms", formatInterval(250))
        assertEquals("1s", formatInterval(1_000))
        assertEquals("1.5s", formatInterval(1_500))
        assertEquals("5m", formatInterval(300_000))
        assertEquals("4m30s", formatInterval(270_000))
    }
}
