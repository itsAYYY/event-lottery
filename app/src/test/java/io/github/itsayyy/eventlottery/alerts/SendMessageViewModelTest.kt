package io.github.itsayyy.eventlottery.alerts

import androidx.lifecycle.SavedStateHandle
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.draw.PeopleRepository
import io.github.itsayyy.eventlottery.finding.EventRepository
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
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

/** Writing to some of the people in an event, and how many that are. */
@RunWith(RobolectricTestRunner::class)
class SendMessageViewModelTest {
    @get:Rule
    val firebase = PretendFirebase()

    @Before
    fun anEventAfterItsDraw() = firebase.given("events/swim", swim)

    private fun PretendFirebase.Phone.model(
        firstTo: MessageTo? = null,
        messages: MessageRepository = MessageRepository(database, account),
    ) = SendMessageViewModel(
        eventId = "swim",
        event = EventRepository(database).event("swim"),
        people = PeopleRepository(database).everyone("swim"),
        signIn = account.state,
        messages = messages,
        saved = SavedStateHandle(),
        firstTo = firstTo,
    )

    private suspend fun SendMessageViewModel.ready() = state.first { it.people is Live.Here }

    @Test
    fun onlyThePeopleWhoWereChosenGetIt() = runForReal {
        firebase.givenEntry("Ana", EntryStatus.SELECTED)
        firebase.givenEntry("Ben", EntryStatus.ENROLLED)
        firebase.givenEntry("Cleo", EntryStatus.WAITING)
        val model = firebase.personCalled("Olga").model(MessageTo.NotAnswered)
        assertEquals(1, (model.ready().people as Live.Here).value!!.count(MessageTo.NotAnswered))

        model.type("Are you coming?")
        model.send()

        assertEquals(Sending.Sent(1), model.state.first { it.isDone }.sending)
        assertEquals("Are you coming?", firebase.phoneOf("ana").myAlerts().single().text)
        assertTrue(firebase.phoneOf("ben").myAlerts().isEmpty())
        assertTrue(firebase.phoneOf("cleo").myAlerts().isEmpty())
    }

    @Test
    fun withoutAChoiceItStartsWithPeopleWhoCanGetIt() = runForReal {
        firebase.givenEntry("Ben", EntryStatus.ENROLLED)
        assertEquals(MessageTo.Everyone, firebase.personCalled("Olga").model().ready().to)
    }

    @Test
    fun aMessageHasToSaySomething() = runForReal {
        firebase.givenEntry("Cleo")
        val model = firebase.personCalled("Olga").model()
        model.ready()
        model.type("   ")
        model.send()
        assertFalse(model.state.first { it.saysNothing }.isDone)
        model.type("Hi")
        assertFalse(model.state.first { !it.saysNothing }.saysNothing)
    }

    @Test
    fun aMessageStopsAtWhatAnAlertCanHold() = runForReal {
        val model = firebase.personCalled("Olga").model()
        model.type("a".repeat(501))
        assertEquals(500, model.typed.value.length)
    }

    @Test
    fun withoutAConnectionTheWordsStay() = runForReal {
        firebase.givenEntry("Cleo")
        val olga = firebase.personCalled("Olga")
        withoutConnection { nowhere ->
            val model = olga.model(messages = MessageRepository(nowhere, olga.account))
            model.ready()
            model.type("Hi")
            model.send()
            val after = model.state.first { it.sending != null }
            assertEquals(Sending.Failed(Problem.NoConnection), after.sending)
            assertFalse(after.isDone)
            assertEquals("Hi", model.typed.value)
        }
    }

    @Test
    fun someoneWhoDoesNotRunTheEventCannotWriteToIt() = runForReal {
        assertNull((firebase.personCalled("Ben").model().ready().people as Live.Here).value)
    }
}
