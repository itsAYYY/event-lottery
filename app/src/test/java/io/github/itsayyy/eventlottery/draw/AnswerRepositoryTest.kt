package io.github.itsayyy.eventlottery.draw

import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Ana got one of two spots, and has 3 days to answer. */
@RunWith(RobolectricTestRunner::class)
class AnswerRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val drawnEvent = closedEvent(spots = 2, takenSpots = 1).copy(drawnAt = daysAgo(1), answerDays = 3)
    private val picked = entryOf("Ana", EntryStatus.SELECTED).copy(selectedAt = daysAgo(1))
    private val accepted = picked.copy(status = EntryStatus.ENROLLED, answeredAt = daysAgo(0))
    private val declined = accepted.copy(status = EntryStatus.CANCELLED, cancelledBy = CancelledBy.ENTRANT)

    private fun given(entry: Entry) {
        firebase.given(drawnEvent)
        firebase.given(entry)
    }

    private fun PretendFirebase.Phone.answers() = AnswerRepository(database, account)

    @Test
    fun acceptingSavesTheSpot() = runForReal {
        given(picked)
        val ana = firebase.phoneOf("ana")

        assertEquals(AnswerResult.Saved, ana.answers().accept("swim"))

        val entry = ana.database.savedEntry("ana")
        assertEquals(EntryStatus.ENROLLED, entry.status)
        assertNotNull(entry.answeredAt)
        assertEquals(1, ana.database.savedEvent().takenSpots)
    }

    @Test
    fun acceptingTwiceIsFine() = runForReal {
        given(accepted)
        assertEquals(AnswerResult.Saved, firebase.phoneOf("ana").answers().accept("swim"))
    }

    @Test
    fun acceptingJustBeforeTimeRunsOutWorks() = runForReal {
        val almostThreeDaysAgo = Instant.now() - Duration.ofDays(3) + Duration.ofMinutes(1)
        given(picked.copy(selectedAt = Timestamp(almostThreeDaysAgo)))
        assertEquals(AnswerResult.Saved, firebase.phoneOf("ana").answers().accept("swim"))
    }

    @Test
    fun acceptingJustAfterTimeRanOutIsTooLate() = runForReal {
        val threeDaysAgo = Instant.now() - Duration.ofDays(3) - Duration.ofSeconds(1)
        given(picked.copy(selectedAt = Timestamp(threeDaysAgo)))
        val ana = firebase.phoneOf("ana")
        assertEquals(AnswerResult.TooLate, ana.answers().accept("swim"))
        assertEquals(EntryStatus.SELECTED, ana.database.savedEntry("ana").status)
    }

    @Test
    fun peopleWhoWereNotPickedCannotAccept() = runForReal {
        given(entryOf("Ana"))
        assertEquals(AnswerResult.NoSpot, firebase.phoneOf("ana").answers().accept("swim"))
    }

    @Test
    fun peopleTheOrganizerCancelledCannotAccept() = runForReal {
        given(picked.copy(status = EntryStatus.CANCELLED, cancelledBy = CancelledBy.ORGANIZER))
        assertEquals(AnswerResult.NoSpot, firebase.phoneOf("ana").answers().accept("swim"))
    }

    @Test
    fun peopleWhoNeverJoinedCannotAccept() = runForReal {
        firebase.given(drawnEvent)
        assertEquals(AnswerResult.NoSpot, firebase.phoneOf("ana").answers().accept("swim"))
    }

    @Test
    fun aSpotInARemovedEventCannotBeAccepted() = runForReal {
        given(picked)
        firebase.given(drawnEvent.copy(removed = true))
        assertEquals(AnswerResult.EventRemoved, firebase.phoneOf("ana").answers().accept("swim"))
    }

    @Test
    fun undoingAnAcceptGoesBackToTheChoice() = runForReal {
        given(accepted)
        val ana = firebase.phoneOf("ana")

        assertEquals(AnswerResult.Saved, ana.answers().undo("swim"))

        val entry = ana.database.savedEntry("ana")
        assertEquals(EntryStatus.SELECTED, entry.status)
        assertNull(entry.answeredAt)
        assertEquals(picked.selectedAt, entry.selectedAt)
    }

    @Test
    fun undoingAnAcceptAfterTimeRanOutIsTooLate() = runForReal {
        given(accepted.copy(selectedAt = daysAgo(4)))
        val ana = firebase.phoneOf("ana")
        assertEquals(AnswerResult.TooLate, ana.answers().undo("swim"))
        assertEquals(EntryStatus.ENROLLED, ana.database.savedEntry("ana").status)
    }

    @Test
    fun decliningGivesTheSpotBack() = runForReal {
        given(picked)
        val ana = firebase.phoneOf("ana")

        assertEquals(AnswerResult.Saved, ana.answers().decline("swim"))

        val entry = ana.database.savedEntry("ana")
        assertEquals(EntryStatus.CANCELLED, entry.status)
        assertEquals(CancelledBy.ENTRANT, entry.cancelledBy)
        assertNotNull(entry.answeredAt)
        assertEquals(0, ana.database.savedEvent().takenSpots)
    }

    @Test
    fun givingUpASpotAfterAcceptingItWorks() = runForReal {
        given(accepted)
        val ana = firebase.phoneOf("ana")
        assertEquals(AnswerResult.Saved, ana.answers().decline("swim"))
        assertEquals(EntryStatus.CANCELLED, ana.database.savedEntry("ana").status)
        assertEquals(0, ana.database.savedEvent().takenSpots)
    }

    @Test
    fun decliningTwiceGivesBackOneSpot() = runForReal {
        given(picked)
        firebase.given(drawnEvent.copy(takenSpots = 2))
        val ana = firebase.phoneOf("ana")
        ana.answers().decline("swim")
        assertEquals(AnswerResult.Saved, ana.answers().decline("swim"))
        assertEquals(1, ana.database.savedEvent().takenSpots)
    }

    @Test
    fun twoPeopleDecliningAtOnceGiveBackBothSpots() = runForReal {
        given(picked)
        firebase.given(picked.copy(userId = "ben", name = "Ben", email = "ben@example.com"))
        firebase.given(drawnEvent.copy(takenSpots = 2))
        val ana = firebase.phoneOf("ana")
        val ben = firebase.phoneOf("ben")

        val results = coroutineScope { listOf(ana, ben).map { async { it.answers().decline("swim") } }.awaitAll() }

        assertEquals(listOf(AnswerResult.Saved, AnswerResult.Saved), results)
        assertEquals(0, ana.database.savedEvent().takenSpots)
    }

    @Test
    fun peopleStillWaitingHaveNothingToDecline() = runForReal {
        given(entryOf("Ana"))
        assertEquals(AnswerResult.NoSpot, firebase.phoneOf("ana").answers().decline("swim"))
    }

    @Test
    fun undoingADeclineGetsTheSpotBack() = runForReal {
        given(declined)
        firebase.given(drawnEvent.copy(takenSpots = 1))
        val ana = firebase.phoneOf("ana")

        assertEquals(AnswerResult.Saved, ana.answers().undo("swim"))

        val entry = ana.database.savedEntry("ana")
        assertEquals(EntryStatus.SELECTED, entry.status)
        assertNull(entry.cancelledBy)
        assertEquals(2, ana.database.savedEvent().takenSpots)
    }

    @Test
    fun undoingADeclineAfterSomeoneElseGotTheSpotSaysSo() = runForReal {
        given(declined)
        firebase.given(drawnEvent.copy(takenSpots = 2))
        assertEquals(AnswerResult.SpotTaken, firebase.phoneOf("ana").answers().undo("swim"))
    }

    @Test
    fun undoingADeclineAfterTimeRanOutIsTooLate() = runForReal {
        given(declined.copy(selectedAt = daysAgo(4)))
        assertEquals(AnswerResult.TooLate, firebase.phoneOf("ana").answers().undo("swim"))
    }

    @Test
    fun peopleTheOrganizerCancelledCannotUndoIt() = runForReal {
        given(picked.copy(status = EntryStatus.CANCELLED, cancelledBy = CancelledBy.ORGANIZER))
        assertEquals(AnswerResult.NoSpot, firebase.phoneOf("ana").answers().undo("swim"))
    }
}
