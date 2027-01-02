package io.github.itsayyy.eventlottery.organizing

import androidx.lifecycle.SavedStateHandle
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.givenEntry
import io.github.itsayyy.eventlottery.alerts.myAlerts
import io.github.itsayyy.eventlottery.alerts.personCalled
import io.github.itsayyy.eventlottery.alerts.swim
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.EventRepository as FindingEvents
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TakeDownViewModelTest {
    @get:Rule
    val firebase = PretendFirebase()

    @Before
    fun anEventWithTwoPeople() {
        firebase.given("events/swim", swim)
        firebase.givenEntry("Ana", EntryStatus.WAITING)
        firebase.givenEntry("Ben", EntryStatus.CANCELLED)
    }

    private fun PretendFirebase.Phone.model(): TakeDownViewModel {
        val found = FindingEvents(database)
        return TakeDownViewModel(
            eventId = "swim",
            event = found.event("swim"),
            me = account.userId,
            poster = found.poster("swim"),
            takeDowns = TakeDownRepository(database, account),
            saved = SavedStateHandle(),
        )
    }

    private suspend fun TakeDownViewModel.ready() = state.first { it.event is Live.Here && it.people != null && it.me.isNotEmpty() }

    @Test
    fun everyoneWhoJoinedCountsAlsoWhoGaveUp() = runForReal {
        val state = firebase.personCalled("Olga").model().ready()
        assertEquals(2, state.people)
        assertTrue(state.canTakeDown && state.canHandOver)
        assertFalse(state.isDown)
    }

    @Test
    fun takingItDownSaysHowManyWereTold() = runForReal {
        val model = firebase.personCalled("Olga").model()
        model.ready()
        model.takeDown("The pool is closing.")

        val done = model.state.first { it.isDown }

        assertEquals(2, done.told)
        assertEquals("The pool is closing.", firebase.phoneOf("ana").myAlerts().single().text)
    }

    @Test
    fun peopleHaveToKnowSomething() = runForReal {
        val model = firebase.personCalled("Olga").model()
        model.ready()
        model.takeDown("  ")
        assertTrue(model.state.first { it.saysNothing }.event.let { (it as Live.Here).value?.removed == false })
        model.type("Sorry!")
        assertFalse(model.state.first { !it.saysNothing }.saysNothing)
        assertEquals("Sorry!", model.typed.value)
    }

    @Test
    fun aCoOrganizerCannotTakeItDown() = runForReal {
        firebase.given("events/swim", swim.copy(organizerIds = listOf("olga", "omar")))
        assertFalse(firebase.personCalled("Omar").model().ready().canTakeDown)
    }

    @Test
    fun theLastOrganizerCanWithoutAnOwnerButHasNobodyToHandItTo() = runForReal {
        firebase.given("events/swim", swim.copy(organizerIds = listOf("omar")))
        val state = firebase.personCalled("Omar").model().ready()
        assertTrue(state.canTakeDown)
        assertFalse(state.canHandOver)
    }

    @Test
    fun anEventThatIsAlreadyDownSaysSo() = runForReal {
        firebase.given("events/swim", swim.copy(removed = true))
        val state = firebase.personCalled("Olga").model().state.first { it.event is Live.Here }
        assertTrue(state.isDown)
        assertNull(state.told)
    }
}
