package io.github.itsayyy.eventlottery.draw

import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.runForReal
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
        given(picked.copy(selectedAt = daysAgo(3).plusSeconds(60)))
        assertEquals(AnswerResult.Saved, firebase.phoneOf("ana").answers().accept("swim"))
    }

    @Test
    fun acceptingJustAfterTimeRanOutIsTooLate() = runForReal {
        given(picked.copy(selectedAt = daysAgo(3).plusSeconds(-1)))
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

    private fun Timestamp.plusSeconds(more: Long) = Timestamp(seconds + more, nanoseconds)
}
