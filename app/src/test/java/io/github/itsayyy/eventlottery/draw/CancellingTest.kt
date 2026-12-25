package io.github.itsayyy.eventlottery.draw

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.runForReal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Ana was picked, and Olga runs the event. */
@RunWith(RobolectricTestRunner::class)
class CancellingTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val drawnEvent = closedEvent(spots = 2, takenSpots = 1).copy(drawnAt = daysAgo(1))
    private val picked = entryOf("Ana", EntryStatus.SELECTED).copy(selectedAt = daysAgo(1))

    @Test
    fun theirSpotIsFreeAgain() = runForReal {
        firebase.given(drawnEvent)
        firebase.given(picked)
        val database = firebase.phoneOf("olga").database

        assertEquals(CancelResult.Cancelled, PeopleRepository(database).cancel("swim", "ana"))

        val entry = database.savedEntry("ana")
        assertEquals(EntryStatus.CANCELLED, entry.status)
        assertEquals(CancelledBy.ORGANIZER, entry.cancelledBy)
        assertEquals(0, database.savedEvent().takenSpots)
    }

    @Test
    fun cancellingTwiceFreesOneSpot() = runForReal {
        firebase.given(drawnEvent.copy(takenSpots = 2))
        firebase.given(picked)
        val database = firebase.phoneOf("olga").database
        PeopleRepository(database).cancel("swim", "ana")
        assertEquals(CancelResult.Cancelled, PeopleRepository(database).cancel("swim", "ana"))
        assertEquals(1, database.savedEvent().takenSpots)
    }

    @Test
    fun someoneWhoAcceptedKeepsTheirSpot() = runForReal {
        firebase.given(drawnEvent)
        firebase.given(picked.copy(status = EntryStatus.ENROLLED, answeredAt = daysAgo(0)))
        val database = firebase.phoneOf("olga").database
        assertEquals(CancelResult.AlreadyAccepted, PeopleRepository(database).cancel("swim", "ana"))
        assertEquals(EntryStatus.ENROLLED, database.savedEntry("ana").status)
    }

    @Test
    fun onlyOrganizersCanCancelSomeone() = runForReal {
        firebase.given(drawnEvent)
        firebase.given(picked)
        val ben = PeopleRepository(firebase.phoneOf("ben").database)
        assertEquals(CancelResult.Failed(Problem.NotAllowed), ben.cancel("swim", "ana"))
    }
}
