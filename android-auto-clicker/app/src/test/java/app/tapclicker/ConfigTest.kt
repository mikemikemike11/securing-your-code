package app.tapclicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigTest {
    @Test
    fun roundTrips() {
        val c = Config(
            mutableListOf(Target(10, 20, 250, 30), Target(300, 400, 1000, 500)),
            StopRule(StopMode.CYCLES, cycles = 7, minutes = 3),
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
        assertEquals(StopRule(StopMode.FOREVER, cycles = 1, minutes = 1), c.stop)
        assertEquals(listOf(Target(5, 6, Target.MIN_DELAY_MS, Target.MIN_HOLD_MS)), c.targets)
    }
}
