package io.github.itsayyy.eventlottery.finding

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChancesTest {
    private fun chances(waiting: Int, spots: Int) = openEvent().copy(waitingCount = waiting, spots = spots).chances(noon)

    @Test
    fun theyAreRoundedToTenths() {
        assertEquals(Chances(4, 10), chances(waiting = 48, spots = 20))
        assertEquals(Chances(1, 10), chances(waiting = 100, spots = 10))
    }

    @Test
    fun whenThereAreEnoughSpotsEveryoneGetsOne() {
        assertEquals(true, chances(waiting = 20, spots = 20)?.isEveryone)
        assertEquals(true, chances(waiting = 1, spots = 20)?.isEveryone)
    }

    @Test
    fun whenOnePersonIsLeftOutItIsNotEveryone() {
        assertEquals(Chances(9, 10), chances(waiting = 100, spots = 99))
    }

    @Test
    fun smallChancesDoNotSoundBiggerThanTheyAre() {
        assertEquals(Chances(1, 11), chances(waiting = 110, spots = 10))
        assertEquals(Chances(1, 60), chances(waiting = 1240, spots = 20))
        assertEquals(Chances(1, 500), chances(waiting = 500, spots = 1))
    }

    @Test
    fun withoutADrawToComeThereAreNone() {
        val event = openEvent().copy(waitingCount = 48)
        assertNull(event.copy(waitingCount = 0).chances(noon))
        assertNull(event.copy(drawnAt = noon.saved()).chances(noon))
        assertNull(event.copy(removed = true).chances(noon))
        assertNull(event.chances(noon + Duration.ofDays(30)))
    }
}
