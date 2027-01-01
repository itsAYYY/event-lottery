package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.GeoPoint
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.map
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PeopleRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private fun PeopleRepository.list(eventId: String, which: (EventPeople) -> List<Entry>) = everyone(eventId).map { it.map(which) }

    private fun PeopleRepository.waiting(eventId: String) = list(eventId, EventPeople::waiting)

    private fun PeopleRepository.selected(eventId: String) = list(eventId, EventPeople::selected)

    private fun PeopleRepository.enrolled(eventId: String) = list(eventId, EventPeople::enrolled)

    private fun PeopleRepository.cancelled(eventId: String) = list(eventId, EventPeople::cancelled)

    private suspend fun olgasPeople() = PeopleRepository(firebase.phoneOf("olga").database)

    private suspend fun Flow<Live<List<Entry>>>.names() = (first { it is Live.Here } as Live.Here).value.map { it.name }

    @Test
    fun theWaitingListStartsWithWhoeverJoinedFirst() = runForReal {
        firebase.given(closedEvent(waitingCount = 2))
        firebase.given(entryOf("Ana").copy(joinedAt = daysAgo(2)))
        firebase.given(entryOf("Ben").copy(joinedAt = daysAgo(3)))
        assertEquals(listOf("Ben", "Ana"), olgasPeople().waiting("swim").names())
    }

    @Test
    fun theWaitingListLeavesOutPeopleWhoWerePicked() = runForReal {
        firebase.given(closedEvent(waitingCount = 1, takenSpots = 2))
        firebase.given(entryOf("Ana"))
        firebase.given(entryOf("Ben", EntryStatus.SELECTED))
        firebase.given(entryOf("Cara", EntryStatus.ENROLLED))
        firebase.given(entryOf("Dev", EntryStatus.CANCELLED))
        assertEquals(listOf("Ana"), olgasPeople().waiting("swim").names())
    }

    @Test
    fun theWaitingListChangesWhenSomeoneLeaves() = runForReal {
        firebase.given(closedEvent(waitingCount = 2))
        firebase.givenWaiting("Ana", "Ben")
        val waiting = olgasPeople().waiting("swim")
        assertEquals(setOf("Ana", "Ben"), waiting.names().toSet())

        val ana = firebase.phoneOf("ana")
        EntryRepository(ana.database, ana.account).leave("swim")

        val left = waiting.first { it is Live.Here && it.value.size == 1 } as Live.Here
        assertEquals(listOf("Ben"), left.value.map { it.name })
    }

    @Test
    fun nobodyElseCanSeeTheWaitingList() = runForReal {
        firebase.given(closedEvent(waitingCount = 1))
        firebase.givenWaiting("Ana")
        val people = PeopleRepository(firebase.phoneOf("ana").database)
        assertEquals(Live.Failed(Problem.NotAllowed), people.waiting("swim").first { it != Live.Loading })
    }

    @Test
    fun selectedPeopleStartWithTheLeastTimeLeft() = runForReal {
        firebase.given(closedEvent(spots = 2, takenSpots = 2).copy(drawnAt = daysAgo(2)))
        firebase.given(entryOf("Ana", EntryStatus.SELECTED).copy(selectedAt = daysAgo(1)))
        firebase.given(entryOf("Ben", EntryStatus.SELECTED).copy(selectedAt = daysAgo(2)))
        assertEquals(listOf("Ben", "Ana"), olgasPeople().selected("swim").names())
    }

    @Test
    fun selectedPeopleAreOnlyTheOnesWhoHaveNotAnswered() = runForReal {
        firebase.given(closedEvent(spots = 3, waitingCount = 1, takenSpots = 2).copy(drawnAt = daysAgo(1)))
        firebase.given(entryOf("Ana"))
        firebase.given(entryOf("Ben", EntryStatus.SELECTED).copy(selectedAt = daysAgo(1)))
        firebase.given(entryOf("Cara", EntryStatus.ENROLLED).copy(selectedAt = daysAgo(1)))
        firebase.given(entryOf("Dev", EntryStatus.CANCELLED).copy(selectedAt = daysAgo(1)))
        assertEquals(listOf("Ben"), olgasPeople().selected("swim").names())
    }

    @Test
    fun peopleMoveToTheSelectedListWhenTheirNameIsDrawn() = runForReal {
        firebase.given(closedEvent(spots = 1, waitingCount = 1))
        firebase.givenWaiting("Ana")
        val olga = firebase.phoneOf("olga").database
        val selected = PeopleRepository(olga).selected("swim")
        assertEquals(emptyList<String>(), selected.names())

        DrawRepository(olga).drawNames("swim")

        val drawn = selected.first { it is Live.Here && it.value.isNotEmpty() } as Live.Here
        assertEquals(listOf("Ana"), drawn.value.map { it.name })
    }

    @Test
    fun cancelledPeopleComeWithTheReason() = runForReal {
        firebase.given(closedEvent(waitingCount = 1).copy(drawnAt = daysAgo(4)))
        firebase.given(entryOf("Ana"))
        firebase.given(entryOf("Dev", EntryStatus.CANCELLED).copy(cancelledBy = CancelledBy.NO_ANSWER))
        firebase.given(entryOf("Ben", EntryStatus.CANCELLED).copy(cancelledBy = CancelledBy.ENTRANT))
        firebase.given(entryOf("Cara", EntryStatus.CANCELLED).copy(cancelledBy = CancelledBy.ORGANIZER))

        val cancelled = olgasPeople().cancelled("swim").first { it is Live.Here } as Live.Here

        assertEquals(
            listOf("Ben" to CancelledBy.ENTRANT, "Cara" to CancelledBy.ORGANIZER, "Dev" to CancelledBy.NO_ANSWER),
            cancelled.value.map { it.name to it.cancelledBy },
        )
    }

    @Test
    fun namesAreSortedLikeAnAlphabet() {
        val people = listOf("Zoe", "fay", "Élodie", "Dev").map { entryOf(it) }
        assertEquals(listOf("Dev", "Élodie", "fay", "Zoe"), people.sortedByName().map { it.name })
    }

    @Test
    fun enrolledPeopleAreOnlyTheOnesWhoAccepted() = runForReal {
        firebase.given(closedEvent(spots = 3, waitingCount = 1, takenSpots = 3).copy(drawnAt = daysAgo(1)))
        firebase.given(entryOf("Ana"))
        firebase.given(entryOf("Ben", EntryStatus.SELECTED).copy(selectedAt = daysAgo(1)))
        firebase.given(entryOf("Fay", EntryStatus.ENROLLED).copy(selectedAt = daysAgo(1)))
        firebase.given(entryOf("Cara", EntryStatus.ENROLLED).copy(selectedAt = daysAgo(1)))
        firebase.given(entryOf("Dev", EntryStatus.CANCELLED).copy(selectedAt = daysAgo(1)))
        assertEquals(listOf("Cara", "Fay"), olgasPeople().enrolled("swim").names())
    }

    @Test
    fun theMapHasEveryoneWhoSharedTheirLocation() = runForReal {
        val riverside = GeoPoint(53.54, -113.49)
        val downtown = GeoPoint(53.55, -113.50)
        firebase.given(closedEvent(waitingCount = 2, takenSpots = 1))
        firebase.given(entryOf("Ana").copy(location = riverside))
        firebase.given(entryOf("Ben"))
        firebase.given(entryOf("Cara", EntryStatus.SELECTED).copy(location = downtown, selectedAt = daysAgo(1)))

        val onTheMap = olgasPeople().withLocation("swim").first { it is Live.Here } as Live.Here

        assertEquals(listOf("Ana" to riverside, "Cara" to downtown), onTheMap.value.map { it.name to it.location })
    }

    @Test
    fun nobodyElseCanSeeWherePeopleJoined() = runForReal {
        firebase.given(closedEvent(waitingCount = 1))
        firebase.given(entryOf("Ana").copy(location = GeoPoint(53.54, -113.49)))
        val people = PeopleRepository(firebase.phoneOf("ben").database)
        assertEquals(Live.Failed(Problem.NotAllowed), people.withLocation("swim").first { it != Live.Loading })
    }
}
