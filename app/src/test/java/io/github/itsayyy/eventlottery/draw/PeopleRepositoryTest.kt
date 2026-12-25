package io.github.itsayyy.eventlottery.draw

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PeopleRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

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
}
