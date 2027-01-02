package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EventRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val now = Instant.now()

    private fun closing(id: String, inHours: Long) =
        openEvent(id, now).copy(registrationClosesAt = (now + Duration.ofHours(inHours)).saved())

    private suspend fun <T> Flow<Live<T>>.firstAnswer(): T = (first { it is Live.Here } as Live.Here).value

    @Test
    fun publicEventsComeWithTheOnesClosingSoonestFirst() = runForReal {
        firebase.given("events/later", closing("later", inHours = 5))
        firebase.given("events/sooner", closing("sooner", inHours = 1))
        val events = EventRepository(firebase.phoneOf("ana").database).publicEvents().firstAnswer()
        assertEquals(listOf("sooner", "later"), events.map(Event::id))
    }

    @Test
    fun closedPrivateAndRemovedEventsStayOut() = runForReal {
        firebase.given("events/closed", closing("closed", inHours = -1))
        firebase.given("events/private", closing("private", inHours = 1).copy(inviteOnly = true))
        firebase.given("events/removed", closing("removed", inHours = 1).copy(removed = true))
        firebase.given("events/open", closing("open", inHours = 1))
        val events = EventRepository(firebase.phoneOf("ana").database).publicEvents().firstAnswer()
        assertEquals(listOf("open"), events.map(Event::id))
    }

    @Test
    fun someoneFindsEveryEventTheyRunAlsoPrivateAndRemovedOnes() = runForReal {
        fun startingIn(id: String, days: Long) = openEvent(id, now).copy(startsAt = (now + Duration.ofDays(days)).saved())
        firebase.given("events/own", startingIn("own", 1).copy(ownerId = "ana", organizerIds = listOf("ana"), inviteOnly = true))
        firebase.given("events/helping", startingIn("helping", 2).copy(organizerIds = listOf("olga", "ana")))
        firebase.given("events/removed", startingIn("removed", 3).copy(ownerId = "ana", organizerIds = listOf("ana"), removed = true))
        firebase.given("events/other", startingIn("other", 4))
        val events = EventRepository(firebase.phoneOf("ana").database).eventsRunBy("ana").firstAnswer()
        assertEquals(listOf("removed", "helping", "own"), events.map(Event::id))
    }

    @Test
    fun noEventsAtAllIsAnEmptyListNotAProblem() = runForReal {
        assertEquals(emptyList<Event>(), EventRepository(firebase.phoneOf("ana").database).publicEvents().firstAnswer())
    }

    @Test
    fun theNumberOfPeopleWaitingFollowsWhoJoins() = runForReal {
        firebase.given("events/swim", openEvent("swim", now).copy(waitingCount = 4))
        firebase.given("users/ben", Profile("Ben", "ben@example.com", createdAt = now.saved()))
        val ben = firebase.phoneOf("ben")
        val sizes = EventRepository(firebase.phoneOf("ana").database).event("swim")
            .filterIsInstance<Live.Here<Event?>>()
            .map { it.value?.waitingCount }
            .distinctUntilChanged()
            .onEach { if (it == 4) EntryRepository(ben.database, ben.account).join("swim") }
            .take(2)
            .toList()
        assertEquals(listOf(4, 5), sizes)
    }

    @Test
    fun anEventIsOldWhileThereIsNoConnection() = runForReal {
        firebase.given("events/swim", openEvent("swim", now))
        val phone = firebase.phoneOf("ana")
        val old = EventRepository(phone.database).event("swim")
            .filterIsInstance<Live.Here<Event?>>()
            .map { it.isOld }
            .distinctUntilChanged()
            .withIndex()
            .onEach { (step, _) ->
                if (step == 0) phone.database.firestore.disableNetwork()
                if (step == 1) phone.database.firestore.enableNetwork()
            }
            .map { it.value }
            .take(3)
            .toList()
        assertEquals(listOf(false, true, false), old)
    }

    @Test
    fun nothingSavedAndNoConnectionIsAProblem() = runForReal {
        firebase.given("events/swim", openEvent("swim", now))
        val phone = firebase.phoneOf("ana")
        phone.database.firestore.disableNetwork().await()
        val events = EventRepository(phone.database)
        val noConnection = Live.Failed(Problem.NoConnection)
        assertEquals(noConnection, events.event("swim").first { it != Live.Loading })
        assertEquals(noConnection, events.publicEvents().first { it != Live.Loading })
    }

    @Test
    fun anIdWithoutAnEventIsNotAProblem() = runForReal {
        assertNull(EventRepository(firebase.phoneOf("ana").database).event("nothing").firstAnswer())
    }

    @Test
    fun aPrivateEventIsHiddenFromPeopleWithoutAnInvite() = runForReal {
        firebase.given("events/swim", openEvent("swim", now).copy(inviteOnly = true))
        val seen = EventRepository(firebase.phoneOf("ana").database).event("swim").first { it != Live.Loading }
        assertEquals(Live.Failed(Problem.NotAllowed), seen)
    }
}
