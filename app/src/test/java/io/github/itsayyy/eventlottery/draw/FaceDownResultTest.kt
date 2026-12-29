package io.github.itsayyy.eventlottery.draw

import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.EntryStatus
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Names were drawn yesterday, and everyone who was picked has 3 days to answer. */
class FaceDownResultTest {
    private val now = Instant.now()
    private val yesterday = daysAgo(1)
    private val drawn = closedEvent().copy(drawnAt = yesterday, answerDays = 3)
    private val notPicked = entryOf("Ana")
    private val picked = entryOf("Ana", EntryStatus.SELECTED).copy(selectedAt = yesterday)

    @Test
    fun pickedOrNotTheResultWaitsTheSameWay() {
        assertEquals(yesterday, drawn.faceDownResult(picked, now))
        assertEquals(yesterday, drawn.faceDownResult(notPicked, now))
    }

    @Test
    fun thereIsNoResultBeforeNamesAreDrawn() = assertNull(drawn.copy(drawnAt = null).faceDownResult(notPicked, now))

    @Test
    fun aResultThatWasTurnedOverStaysThatWay() {
        assertNull(drawn.faceDownResult(picked.copy(seenDrawAt = yesterday), now))
        assertNull(drawn.faceDownResult(notPicked.copy(seenDrawAt = yesterday), now))
    }

    @Test
    fun aReplacementDrawIsANewResultForEveryoneInIt() {
        val today = daysAgo(0)
        val drawnAgain = drawn.copy(drawnAt = today)
        assertEquals("still not picked", today, drawnAgain.faceDownResult(notPicked.copy(seenDrawAt = yesterday), now))
        assertEquals("picked this time", today, drawnAgain.faceDownResult(picked.copy(selectedAt = today, seenDrawAt = yesterday), now))
    }

    @Test
    fun aReplacementDrawChangesNothingForSomeoneWhoAlreadyHasASpot() =
        assertNull(drawn.copy(drawnAt = daysAgo(0)).faceDownResult(picked.copy(seenDrawAt = yesterday), now))

    @Test
    fun someoneWhoJoinedAfterTheDrawHasNoResult() =
        assertNull(drawn.copy(drawnAt = daysAgo(3)).faceDownResult(notPicked.copy(joinedAt = daysAgo(2)), now))

    @Test
    fun aSpotThatRanOutOfTimeIsNotWaitingToBeTurnedOver() {
        val deadline = yesterday.toDate().toInstant() + Duration.ofDays(3)
        assertEquals(yesterday, drawn.faceDownResult(picked, deadline))
        assertNull(drawn.faceDownResult(picked, deadline.plusMillis(1)))
    }

    @Test
    fun peopleWhoAnsweredOrLostTheirSpotHaveNothingToTurnOver() {
        assertNull(drawn.faceDownResult(picked.copy(status = EntryStatus.ENROLLED), now))
        assertNull(drawn.faceDownResult(picked.copy(status = EntryStatus.CANCELLED, cancelledBy = CancelledBy.ORGANIZER), now))
    }

    @Test
    fun aRemovedEventHasNoResults() {
        assertNull(drawn.copy(removed = true).faceDownResult(picked, now))
        assertNull(drawn.copy(removed = true).faceDownResult(notPicked, now))
    }
}
