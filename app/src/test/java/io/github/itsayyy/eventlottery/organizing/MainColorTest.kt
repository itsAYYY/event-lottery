package io.github.itsayyy.eventlottery.organizing

import org.junit.Assert.assertEquals
import org.junit.Test

class MainColorTest {
    private val opaque = 0xFF shl 24

    private fun pixels(vararg groups: Pair<Int, Int>) = groups.flatMap { (color, count) -> List(count) { opaque or color } }.toIntArray()

    @Test
    fun aFlatBackgroundKeepsItsExactColour() =
        assertEquals(0xE8502A, mainColor(pixels(0xFFFFFF to 40, 0xE8502A to 60)))

    @Test
    fun coloursThatLookTheSameCountTogether() =
        // Three greens that are each rarer than the red.
        assertEquals(0x216141, mainColor(pixels(0xFF0000 to 25, 0x206040 to 20, 0x216141 to 20, 0x226242 to 20)))

    @Test
    fun coloursAreWrittenTheWayTheDatabaseWantsThem() {
        assertEquals("#00000A", hexColor(0x00000A))
        assertEquals("#E8502A", hexColor(opaque or 0xE8502A))
    }
}
