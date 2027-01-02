package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.runForReal
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Names were drawn 4 days ago, and everyone had 3 days to answer. Fay and Gus are still waiting. */
@RunWith(RobolectricTestRunner::class)
class ReplacementsTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val drawnEvent = closedEvent(spots = 2, waitingCount = 2, takenSpots = 2).copy(drawnAt = daysAgo(4), answerDays = 3)
    private val accepted = entryOf("Ana", EntryStatus.ENROLLED).copy(selectedAt = daysAgo(4), answeredAt = daysAgo(3))
    private val noAnswer = entryOf("Ben", EntryStatus.SELECTED).copy(selectedAt = daysAgo(4))
    private val declined =
        entryOf("Ben", EntryStatus.CANCELLED).copy(selectedAt = daysAgo(4), answeredAt = daysAgo(3), cancelledBy = CancelledBy.ENTRANT)

    private fun DrawOutcome.pickedIds() = (this as DrawOutcome.Drawn).picked.map { it.userId }

    @Test
    fun someoneWhoDeclinedIsReplacedByOnePersonWhoWasWaiting() = runForReal {
        firebase.given(drawnEvent.copy(takenSpots = 1))
        firebase.given(accepted)
        firebase.given(declined)
        firebase.givenWaiting("Fay", "Gus")
        val database = firebase.phoneOf("olga").database

        val picked = DrawRepository(database).drawNames("swim").pickedIds()

        assertEquals(1, picked.size)
        assertTrue(picked.toString(), picked.single() in setOf("fay", "gus"))
        assertEquals(EntryStatus.CANCELLED, database.savedEntry("ben").status)
        assertEquals(2, database.savedEvent().takenSpots)
        assertEquals(1, database.savedEvent().waitingCount)
    }

    @Test
    fun theEventRemembersTheLatestDraw() = runForReal {
        firebase.given(drawnEvent.copy(takenSpots = 1))
        firebase.given(accepted)
        firebase.given(declined)
        firebase.givenWaiting("Fay", "Gus")
        val database = firebase.phoneOf("olga").database

        val picked = DrawRepository(database).drawNames("swim").pickedIds().single()

        assertTrue(database.savedEvent().drawnAt!! > drawnEvent.drawnAt!!)
        assertEquals(database.savedEntry(picked).selectedAt, database.savedEvent().drawnAt)
        assertEquals(2, database.savedEvent().drawnFrom)
        assertEquals(1, database.savedEvent().drawnNames)
    }

    @Test
    fun someoneWhoDidNotAnswerInTimeLosesTheirSpot() = runForReal {
        firebase.given(drawnEvent)
        firebase.given(accepted)
        firebase.given(noAnswer)
        firebase.givenWaiting("Fay", "Gus")
        val database = firebase.phoneOf("olga").database

        val picked = DrawRepository(database).drawNames("swim").pickedIds()

        assertEquals(1, picked.size)
        assertEquals(EntryStatus.CANCELLED, database.savedEntry("ben").status)
        assertEquals(CancelledBy.NO_ANSWER, database.savedEntry("ben").cancelledBy)
        assertEquals(EntryStatus.ENROLLED, database.savedEntry("ana").status)
        assertEquals(2, database.savedEvent().takenSpots)
    }

    @Test
    fun someoneWhoStillHasTimeKeepsTheirSpot() = runForReal {
        firebase.given(drawnEvent)
        firebase.given(accepted)
        firebase.given(noAnswer.copy(selectedAt = daysAgo(2)))
        firebase.givenWaiting("Fay", "Gus")
        val database = firebase.phoneOf("olga").database
        assertEquals(DrawOutcome.NoFreeSpots, DrawRepository(database).drawNames("swim"))
        assertEquals(EntryStatus.SELECTED, database.savedEntry("ben").status)
    }

    @Test
    fun aPhoneWithAFastClockCannotTakeASpotEarly() = runForReal {
        firebase.given(drawnEvent.copy(spots = 3, takenSpots = 2))
        firebase.given(accepted)
        firebase.given(noAnswer.copy(selectedAt = daysAgo(2)))
        firebase.givenWaiting("Fay", "Gus")
        val database = firebase.phoneOf("olga").database
        val twoDaysAhead = Clock.offset(Clock.systemUTC(), Duration.ofDays(2))

        val picked = DrawRepository(database, clock = twoDaysAhead).drawNames("swim").pickedIds()

        assertEquals("The spot that really was free", 1, picked.size)
        assertEquals(EntryStatus.SELECTED, database.savedEntry("ben").status)
    }

    @Test
    fun peopleWhoRanOutOfTimeAreMarkedEvenWhenNobodyIsWaiting() = runForReal {
        firebase.given(drawnEvent.copy(waitingCount = 0))
        firebase.given(accepted)
        firebase.given(noAnswer)
        val database = firebase.phoneOf("olga").database
        assertEquals(DrawOutcome.NobodyWaiting, DrawRepository(database).drawNames("swim"))
        assertEquals(EntryStatus.CANCELLED, database.savedEntry("ben").status)
        assertEquals(1, database.savedEvent().takenSpots)
    }

    @Test
    fun drawingAgainAndAgainNeverOverfillsTheEvent() = runForReal {
        firebase.given(drawnEvent.copy(takenSpots = 1))
        firebase.given(accepted)
        firebase.given(declined)
        firebase.givenWaiting("Fay", "Gus")
        val database = firebase.phoneOf("olga").database

        DrawRepository(database).drawNames("swim")
        assertEquals(DrawOutcome.NoFreeSpots, DrawRepository(database).drawNames("swim"))

        val withASpot = database.entries("swim").get().await().toObjects<Entry>()
            .count { it.status == EntryStatus.SELECTED || it.status == EntryStatus.ENROLLED }
        assertEquals(2, withASpot)
    }

    @Test
    fun theLastMomentToAnswerStillCounts() {
        val deadline = noAnswer.selectedAt!!.toDate().toInstant() + Duration.ofDays(3)
        assertFalse(drawnEvent.isTooLate(noAnswer, deadline))
        assertTrue(drawnEvent.isTooLate(noAnswer, deadline.plusMillis(1)))
    }
}
