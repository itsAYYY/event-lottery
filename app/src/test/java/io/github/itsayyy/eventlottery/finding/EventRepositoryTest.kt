package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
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
    fun noEventsAtAllIsAnEmptyListNotAProblem() = runForReal {
        assertEquals(emptyList<Event>(), EventRepository(firebase.phoneOf("ana").database).publicEvents().firstAnswer())
    }
}
