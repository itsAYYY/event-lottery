package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.runForReal
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CreateEventViewModelTest {
    @get:Rule
    val firebase = PretendFirebase()

    @get:Rule
    val folder = TemporaryFolder()

    private val today = LocalDate.now()

    private fun PretendFirebase.Phone.model() = CreateEventViewModel(
        events = EventRepository(database, account),
        drafts = DraftStore(folder.root),
        userId = account.userId,
        clock = Clock.system(ZoneId.systemDefault()),
    )

    private fun CreateEventViewModel.fillIn() {
        change(Field.Name) { copy(name = "Chess night") }
        change(Field.Date) { copy(date = today.plusDays(20)) }
        change(Field.Time) { copy(time = LocalTime.of(19, 0)) }
        change(Field.Place) { copy(place = "Oak Hall") }
        change(Field.Closes) { copy(closesOn = today.plusDays(10)) }
    }

    private val draft get() = File(folder.root, "event-draft-olga.json")

    /** The draft is written and deleted in the background. */
    private suspend fun waitFor(happened: () -> Boolean) = withTimeout(5_000) { while (!happened()) delay(10) }

    @Test
    fun aMistakeWaitsUntilTheOrganizerLeavesTheField() = runForReal {
        val model = firebase.phoneOf("olga").model()

        model.change(Field.Date) { copy(date = today.minusDays(1)) }
        assertEquals(emptyMap<Field, DraftProblem>(), model.state.value.filled.shownProblems)

        model.leaveField(Field.Date)
        assertEquals(mapOf(Field.Date to DraftProblem.StartsInThePast), model.state.value.filled.shownProblems.filterKeys { it == Field.Date })
    }

    @Test
    fun anEmptyFieldIsNoMistakeUntilTheOrganizerGoesOn() = runForReal {
        val model = firebase.phoneOf("olga").model()

        model.leaveField(Field.Name)
        assertEquals(emptyMap<Field, DraftProblem>(), model.state.value.filled.shownProblems)

        model.next()
        assertEquals(mapOf(Field.Name to DraftProblem.NameMissing), model.state.value.filled.shownProblems)
        assertEquals(Field.Name, model.state.value.filled.jumpTo)
        assertEquals(FormStep.About, model.state.value.filled.step)
    }

    @Test
    fun aMistakeGoesAwayAsSoonAsItIsFixed() = runForReal {
        val model = firebase.phoneOf("olga").model()
        model.next()

        model.change(Field.Name) { copy(name = "C") }

        assertEquals(emptyMap<Field, DraftProblem>(), model.state.value.filled.shownProblems)
    }

    @Test
    fun movingTheEventCanMakeTheLastDayToJoinWrong() = runForReal {
        val model = firebase.phoneOf("olga").model()
        model.fillIn()

        model.change(Field.Date) { copy(date = today.plusDays(5)) }
        model.leaveField(Field.Date)

        assertEquals(mapOf(Field.Closes to DraftProblem.RegistrationClosesAfterTheStart), model.state.value.filled.shownProblems)
    }

    @Test
    fun goingBackReturnsToTheStepBeforeUntilTheFirst() = runForReal {
        val model = firebase.phoneOf("olga").model()
        model.fillIn()
        model.next()
        model.next()

        assertTrue(model.back())
        assertEquals(FormStep.WhenAndWhere, model.state.value.filled.step)
        assertTrue(model.back())
        assertFalse(model.back())
        assertEquals("Chess night", model.state.value.filled.form.name)
    }

    @Test
    fun aPosterIsKeptWithTheDraftAndSavedWithTheEvent() = runForReal {
        firebase.given("users/olga", olga)
        val phone = firebase.phoneOf("olga")
        val sunset = PlacedPoster(PosterPicture(byteArrayOf(1, 2, 3), "#E8502A"), corners = true)
        val first = phone.model()
        first.fillIn()
        first.setPoster(sunset)
        waitFor { File(folder.root, "event-draft-olga.webp").exists() && draft.exists() && "#E8502A" in draft.readText() }

        val again = phone.model()
        assertEquals(true, again.state.first { it.wasKept }.poster?.corners)
        again.create()
        val done = again.state.first { it.progress == Progress.Done }

        val saved = phone.database.posters.document(done.eventId).get().await().toObject(Poster::class.java)
        assertArrayEquals(byteArrayOf(1, 2, 3), saved?.image?.toBytes())
        waitFor { !File(folder.root, "event-draft-olga.webp").exists() }
    }

    @Test
    fun creatingSavesTheEventAndForgetsTheDraft() = runForReal {
        firebase.given("users/olga", olga)
        val phone = firebase.phoneOf("olga")
        val model = phone.model()
        model.fillIn()
        waitFor { draft.exists() }

        model.create()
        val done = model.state.first { it.progress == Progress.Done }

        val saved = phone.database.events.document(done.eventId).get().await().toObject<Event>()
        assertEquals("Chess night", saved?.name)
        waitFor { !draft.exists() }
    }

    @Test
    fun creatingWithoutAProfileSaysSoAndKeepsTheForm() = runForReal {
        val model = firebase.phoneOf("olga").model()
        model.fillIn()

        model.create()
        val failed = model.state.first { it.progress is Progress.Failed }

        assertEquals(Progress.Failed(Saving.Reason.NoProfile), failed.progress)
        assertEquals("Chess night", failed.filled.form.name)
    }

    @Test
    fun creatingStopsAtTheFirstMistake() = runForReal {
        val model = firebase.phoneOf("olga").model()
        model.fillIn()
        model.change(Field.Place) { copy(place = "") }

        model.create()

        assertEquals(FormStep.WhenAndWhere, model.state.value.filled.step)
        assertEquals(Field.Place, model.state.value.filled.jumpTo)
        assertEquals(Progress.Editing, model.state.value.progress)
    }

    @Test
    fun anUnfinishedEventIsStillThereNextTime() = runForReal {
        val phone = firebase.phoneOf("olga")
        val model = phone.model()
        model.fillIn()
        model.next()
        val left = model.state.value
        // Give the phone a moment to write it down.
        while (DraftStore(folder.root).read("olga")?.step != left.filled.step) delay(20)

        val again = phone.model().state.first { it.wasKept }

        assertEquals(left.filled.form, again.filled.form)
        assertEquals(left.eventId, again.eventId)
        assertEquals(FormStep.WhenAndWhere, again.filled.step)
    }

    @Test
    fun startingOverClearsEverything() = runForReal {
        val model = firebase.phoneOf("olga").model()
        model.fillIn()
        val before = model.state.value.eventId
        waitFor { draft.exists() }

        model.startOver()
        waitFor { !draft.exists() }

        assertEquals("", model.state.value.filled.form.name)
        assertFalse(model.state.value.isTouched)
        assertTrue(model.state.value.eventId != before)
        assertNull(model.state.value.filled.jumpTo)
    }
}
