package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RegistrationTest {
    private val opens = Instant.parse("2027-01-04T17:00:00Z")
    private val closes = Instant.parse("2027-01-08T17:00:00Z")
    private val event = Event(
        registrationOpensAt = opens.saved(),
        registrationClosesAt = closes.saved(),
        spots = 20,
        answerDays = 3,
    )

    private fun Instant.saved() = Timestamp(epochSecond, nano)

    @Test
    fun notOpenOneSecondBeforeItOpens() =
        assertEquals(Registration.NotOpenYet, event.registrationAt(opens.minusSeconds(1)))

    @Test
    fun openFromTheMomentItOpens() =
        assertEquals(Registration.Open, event.registrationAt(opens))

    @Test
    fun openUntilOneSecondBeforeItCloses() =
        assertEquals(Registration.Open, event.registrationAt(closes.minusSeconds(1)))

    @Test
    fun closedFromTheMomentItCloses() =
        assertEquals(Registration.Closed, event.registrationAt(closes))

    @Test
    fun openWithOnePlaceLeftOnTheWaitingList() =
        assertEquals(Registration.Open, event.copy(waitingListLimit = 50, waitingCount = 49).registrationAt(opens))

    @Test
    fun fullWhenTheWaitingListReachesItsLimit() =
        assertEquals(Registration.Full, event.copy(waitingListLimit = 50, waitingCount = 50).registrationAt(opens))

    @Test
    fun neverFullWithoutALimit() =
        assertEquals(Registration.Open, event.copy(waitingCount = 100_000).registrationAt(opens))

    @Test
    fun deadlineCountsFromTheMomentSomeoneWasPicked() {
        val picked = Entry(selectedAt = closes.saved())
        assertEquals(closes + Duration.ofDays(3), event.answerDeadline(picked))
    }

    @Test
    fun noDeadlineForSomeoneWhoWasNotPicked() = assertNull(event.answerDeadline(Entry()))
}
