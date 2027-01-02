package io.github.itsayyy.eventlottery.draw

import io.github.itsayyy.eventlottery.data.EntryStatus
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawnCardTest {
    private val now = Instant.now()
    private val yesterday = daysAgo(1)
    private val drawn = closedEvent(spots = 14).copy(drawnAt = yesterday, drawnFrom = 52, drawnNames = 14, answerDays = 3)
    private val notPicked = entryOf("Ana")
    private val picked = entryOf("Ana", EntryStatus.SELECTED).copy(selectedAt = yesterday)

    @Test
    fun aCardHasTheNumbersOfItsDraw() {
        val card = drawn.cardFor(picked, now)!!
        assertTrue(card.hasSpot)
        assertEquals(DrawSize(names = 52, picked = 14), card.size)
        assertEquals(yesterday.toInstant() + Duration.ofDays(3), card.answerBy)
    }

    @Test
    fun exceptForTheSpotBothCardsAreTheSame() =
        assertEquals(drawn.cardFor(picked, now), drawn.cardFor(notPicked, now)!!.copy(hasSpot = true))

    @Test
    fun aSpotFromAnEarlierDrawDoesNotGetTheNumbersOfTheLatest() {
        val drawnAgain = drawn.copy(drawnAt = daysAgo(0), drawnFrom = 38, drawnNames = 2)
        assertNull(drawnAgain.cardFor(picked, now)!!.size)
        assertEquals(DrawSize(names = 38, picked = 2), drawnAgain.cardFor(notPicked, now)!!.size)
    }

    @Test
    fun onlyADrawForEverySpotIsTheFirstRound() {
        assertTrue(drawn.cardFor(notPicked, now)!!.isFirstRound)
        assertFalse(drawn.copy(drawnNames = 2).cardFor(notPicked, now)!!.isFirstRound)
    }

    @Test
    fun aCardThatWasTurnedIsGone() = assertNull(drawn.cardFor(picked.copy(seenDrawAt = yesterday), now))
}
