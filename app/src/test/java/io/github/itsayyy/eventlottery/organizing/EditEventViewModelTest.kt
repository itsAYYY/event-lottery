package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.MessageRepository
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.EventRepository as FindingEvents
import io.github.itsayyy.eventlottery.runForReal
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EditEventViewModelTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val today = LocalDate.now()
    private val chess = EventForm(
        name = "Chess night",
        date = today.plusDays(20),
        time = LocalTime.of(19, 0),
        place = "Oak Hall",
        spots = "16",
        opensOn = today.minusDays(1),
        closesOn = today.plusDays(10),
    ).toDraft(ZoneId.systemDefault()).toEvent("olga", "Olga")

    private fun PretendFirebase.Phone.model() = EditEventViewModel(
        eventId = "chess",
        source = FindingEvents(database).event("chess"),
        userId = account.userId,
        events = EventRepository(database, account),
        messages = MessageRepository(database, account),
        keeper = EventPoster("chess", FindingEvents(database).event("chess"), FindingEvents(database).poster("chess"), PosterRepository(database)),
    )

    private suspend fun EditEventViewModel.opened() = state.first { it is EditEventState.Open } as EditEventState.Open

    private suspend fun EditEventViewModel.finished() =
        (state.first { it is EditEventState.Open && it.progress is EditProgress.Done } as EditEventState.Open).progress

    private fun EditEventViewModel.now() = state.value as EditEventState.Open

    private suspend fun PretendFirebase.Phone.savedChess() =
        database.events.document("chess").get().await().toObject(Event::class.java)!!

    @Test
    fun theFormOpensWithWhatWasSaved() = runForReal {
        firebase.given("events/chess", chess)
        val opened = firebase.phoneOf("olga").model().opened()
        assertEquals("Chess night", opened.filled.form.name)
        assertEquals(today.plusDays(10), opened.filled.form.closesOn)
    }

    @Test
    fun aSmallChangeIsSavedWithoutAsking() = runForReal {
        firebase.given("events/chess", chess.copy(waitingCount = 3))
        val phone = firebase.phoneOf("olga")
        val model = phone.model()
        model.opened()

        model.change(Field.Name) { copy(name = "Chess and tea") }
        model.save()

        assertEquals(EditProgress.Done(wereTold = false), model.finished())
        assertEquals("Chess and tea", phone.savedChess().name)
    }

    @Test
    fun movingAnEventAsksFirstWhenPeopleJoined() = runForReal {
        firebase.given("events/chess", chess.copy(waitingCount = 3))
        val phone = firebase.phoneOf("olga")
        val model = phone.model()
        model.opened()

        model.change(Field.Place) { copy(place = "Library") }
        model.save()

        assertEquals(EditQuestion.TellPeople, model.now().question)
        assertEquals("Oak Hall", phone.savedChess().place)
    }

    @Test
    fun movingAnEventNobodyJoinedNeedsNoQuestion() = runForReal {
        firebase.given("events/chess", chess)
        val model = firebase.phoneOf("olga").model()
        model.opened()

        model.change(Field.Place) { copy(place = "Library") }
        model.save()

        assertEquals(EditProgress.Done(wereTold = false), model.finished())
    }

    @Test
    fun peopleWhoAreWaitingAndPeopleWhoWerePickedAreBothTold() = runForReal {
        firebase.given("users/olga", olga)
        firebase.given("events/chess", chess.copy(waitingCount = 1, takenSpots = 1))
        firebase.given("events/chess/entries/ana", Entry("ana", "chess"))
        firebase.given("events/chess/entries/ben", Entry("ben", "chess", status = EntryStatus.ENROLLED))
        val model = firebase.phoneOf("olga").model()
        model.opened()

        model.change(Field.Place) { copy(place = "Library") }
        model.saveAndTell("It's in the library now.")

        assertEquals(EditProgress.Done(wereTold = true), model.finished())
        for (person in listOf("ana", "ben")) {
            val alerts = firebase.phoneOf(person).database.alerts(person).get().await().toObjects<Alert>()
            assertEquals(listOf("It's in the library now."), alerts.map { it.text })
        }
    }

    @Test
    fun whenPeopleCannotBeToldTheChangeIsStillSaved() = runForReal {
        // Without a profile there's no name to send an alert from.
        firebase.given("events/chess", chess.copy(waitingCount = 1))
        firebase.given("events/chess/entries/ana", Entry("ana", "chess"))
        val phone = firebase.phoneOf("olga")
        val model = phone.model()
        model.opened()

        model.change(Field.Place) { copy(place = "Library") }
        model.saveAndTell("It's in the library now.")
        val left = model.state.first { it is EditEventState.Open && it.progress is EditProgress.NotTold } as EditEventState.Open

        // Nobody was picked, so only the waiting list still has to hear.
        assertEquals(EditProgress.NotTold(setOf(Audience.WAITING)), left.progress)
        assertEquals("Library", phone.savedChess().place)
    }

    @Test
    fun tellingPeopleAgainReachesWhoHasNotHeard() = runForReal {
        firebase.given("events/chess", chess.copy(waitingCount = 1))
        firebase.given("events/chess/entries/ana", Entry("ana", "chess"))
        val model = firebase.phoneOf("olga").model()
        model.opened()
        model.change(Field.Place) { copy(place = "Library") }
        model.saveAndTell("It's in the library now.")
        model.state.first { it is EditEventState.Open && it.progress is EditProgress.NotTold }

        firebase.given("users/olga", olga)
        model.tellAgain("It's in the library now.")

        assertEquals(EditProgress.Done(wereTold = true), model.finished())
        val alerts = firebase.phoneOf("ana").database.alerts("ana").get().await().toObjects<Alert>()
        assertEquals(listOf("It's in the library now."), alerts.map { it.text })
    }

    @Test
    fun leavingWhileItSavesAsksNothing() = runForReal {
        firebase.given("events/chess", chess)
        val model = firebase.phoneOf("olga").model()
        model.opened()

        model.change(Field.Name) { copy(name = "Chess and tea") }
        model.save()

        assertFalse(model.leave())
        assertNull(model.now().question)
        model.finished()
    }

    @Test
    fun leavingAsksOnlyWhenSomethingChanged() = runForReal {
        firebase.given("events/chess", chess)
        val model = firebase.phoneOf("olga").model()
        model.opened()
        assertTrue(model.leave())

        model.change(Field.Name) { copy(name = "Chess and tea") }
        assertFalse(model.leave())
        assertEquals(EditQuestion.SaveFirst, model.now().question)

        model.closeQuestion()
        assertNull(model.now().question)
    }

    @Test
    fun aMistakeStopsSaving() = runForReal {
        firebase.given("events/chess", chess)
        val phone = firebase.phoneOf("olga")
        val model = phone.model()
        model.opened()

        model.change(Field.Name) { copy(name = "") }
        model.save()

        assertEquals(mapOf(Field.Name to DraftProblem.NameMissing), model.now().filled.shownProblems)
        assertEquals("Chess night", phone.savedChess().name)
    }

    @Test
    fun onlyOrganizersCanOpenTheForm() = runForReal {
        firebase.given("events/chess", chess)
        assertEquals(EditEventState.NotYours, firebase.phoneOf("ana").model().state.first { it != EditEventState.Loading })
    }

    @Test
    fun aRemovedEventCannotBeOpened() = runForReal {
        firebase.given("events/chess", chess.copy(removed = true))
        assertEquals(EditEventState.NotYours, firebase.phoneOf("olga").model().state.first { it != EditEventState.Loading })
    }
}
