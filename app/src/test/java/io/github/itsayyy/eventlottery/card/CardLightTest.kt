package io.github.itsayyy.eventlottery.card

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardLightTest {
    private val light = CardLight()

    private fun CardLight.runFor(milliseconds: Int) = repeat(milliseconds / 10) { step(10f) }

    @Test
    fun startsOff() {
        assertEquals(0f, light.strength, 0f)
        assertFalse(light.moving)
    }

    @Test
    fun comesOnWhereTheFingerLands() {
        light.moveTo(Offset(0.2f, 0.8f))
        light.runFor(milliseconds = 500)
        assertEquals(Offset(0.2f, 0.8f), light.position)
        assertTrue(light.strength > 0.95f)
    }

    @Test
    fun followsTheFinger() {
        light.moveTo(Offset(0f, 0f))
        light.runFor(milliseconds = 100)
        light.moveTo(Offset(1f, 1f))
        light.step(10f)
        assertTrue(light.position.x > 0f && light.position.x < 1f)
        light.runFor(milliseconds = 1000)
        assertEquals(1f, light.position.x, 0.01f)
    }

    @Test
    fun goesOutWhenTheFingerLeaves() {
        light.moveTo(Offset(0.5f, 0.5f))
        light.runFor(milliseconds = 500)
        light.leave()
        light.runFor(milliseconds = 1000)
        assertEquals(0f, light.strength, 0f)
        assertFalse(light.moving)
    }

    @Test
    fun sweepCrossesTheCardOnceAndStops() {
        light.sweep()
        light.runFor(milliseconds = 450)
        assertEquals(0.5f, light.position.x, 0.02f)
        assertEquals(1f, light.strength, 0.01f)
        light.runFor(milliseconds = 460)
        assertEquals(0f, light.strength, 0f)
        assertFalse(light.moving)
    }

    @Test
    fun touchTakesOverFromASweep() {
        light.sweep()
        light.runFor(milliseconds = 300)
        light.moveTo(Offset(0.9f, 0.1f))
        light.runFor(milliseconds = 1000)
        assertEquals(0.9f, light.position.x, 0.01f)
        assertTrue(light.strength > 0.95f)
    }

    @Test
    fun withAnimationsOffTheCardNeverTiltsOrSweeps() {
        val still = CardLight(movementAllowed = false)
        still.sweep()
        assertFalse(still.moving)
        still.moveTo(Offset(0f, 0f))
        still.runFor(milliseconds = 500)
        assertEquals(0f, still.tilt, 0f)
        assertTrue(still.strength > 0.95f)
    }
}
