package io.github.itsayyy.eventlottery.draw

import androidx.lifecycle.viewModelScope
import io.github.itsayyy.eventlottery.alerts.Sending
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.clockFrom
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DrawViewModelTest {
    private val closed = openEvent().copy(registrationClosesAt = noon.saved(), spots = 2, waitingCount = 3)
    private val waiting = listOf("ana", "ben", "cara").map { Entry(it, "swim", name = it) }
    private val event = MutableStateFlow<Live<Event?>>(Live.Here(closed))
    private val people = MutableStateFlow<Live<EventPeople>>(Live.Here(EventPeople(waiting = waiting)))
    private val heard = mutableListOf<String>()

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    private fun TestScope.draw(
        tellChosen: () -> Sending = { Sending.Sent(2) },
        tellNotChosen: () -> Sending = { Sending.Sent(1) },
        drawNames: suspend () -> DrawOutcome = { DrawOutcome.Drawn(waiting.take(2)) },
    ): DrawViewModel {
        val changes = DrawChanges(
            drawNames,
            tellChosen = { tellChosen().also { _ -> heard += "chosen $it" } },
            tellNotChosen = { tellNotChosen().also { heard += "not chosen" } },
            signInAgain = {},
        )
        val model = DrawViewModel(event, people, MutableStateFlow(SignIn.Done("olga")), clockFrom(noon).minutes(), changes)
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        return model
    }

    private val DrawViewModel.before get() = (state.value.before as Live.Here).value!!

    private val DrawViewModel.drawing get() = state.value.drawing

    @Test
    fun everyoneInTheDrawHearsAboutIt() = runTest {
        val model = draw()
        model.drawNames()
        runCurrent()
        assertEquals(Drawing.Done(listOf("ana", "ben"), Telling.Done), model.drawing)
        assertEquals(listOf("chosen [ana, ben]", "not chosen"), heard)
    }

    @Test
    fun theListsStayAsTheyWereWhileTheCardsAreDealt() = runTest {
        val model = draw()
        model.drawNames()
        people.value = Live.Here(EventPeople(waiting = waiting.takeLast(1), selected = waiting.take(2)))
        runCurrent()
        assertEquals(waiting, model.before.people.waiting)
    }

    @Test
    fun tappingTwiceDrawsOnce() = runTest {
        var draws = 0
        val names = CompletableDeferred<DrawOutcome>()
        val model = draw { draws++; names.await() }
        model.drawNames()
        model.drawNames()
        runCurrent()
        assertEquals(1, draws)
        assertEquals(Drawing.Shuffling, model.drawing)
    }

    @Test
    fun leavingTheScreenDoesNotStopTheAlerts() = runTest {
        val names = CompletableDeferred<DrawOutcome>()
        val model = draw { names.await() }
        model.drawNames()
        runCurrent()
        model.viewModelScope.cancel()
        names.complete(DrawOutcome.Drawn(waiting.take(2)))
        runCurrent()
        assertEquals(listOf("chosen [ana, ben]", "not chosen"), heard)
    }

    @Test
    fun aDrawThatDidNotWorkPickedNobodyAndCanBeTriedAgain() = runTest {
        val outcomes = ArrayDeque(listOf(DrawOutcome.Failed(Problem.NoConnection), DrawOutcome.Drawn(waiting.take(2))))
        val model = draw { outcomes.removeFirst() }
        model.drawNames()
        runCurrent()
        assertEquals(Drawing.Failed(Problem.NoConnection), model.drawing)
        assertEquals(emptyList<String>(), heard)
        model.drawNames()
        runCurrent()
        assertEquals(Drawing.Done(listOf("ana", "ben"), Telling.Done), model.drawing)
    }

    @Test
    fun whenTheAlertsDoNotGoOutOnlyTheOnesWhoHaveNotHeardAreToldAgain() = runTest {
        val answers = ArrayDeque(listOf(Sending.Failed(Problem.NoConnection), Sending.Sent(1)))
        val model = draw(tellNotChosen = { answers.removeFirst() })
        model.drawNames()
        runCurrent()
        assertEquals(Telling.Failed, (model.drawing as Drawing.Done).telling)
        model.tellAgain()
        runCurrent()
        assertEquals(Telling.Done, (model.drawing as Drawing.Done).telling)
        assertEquals(listOf("chosen [ana, ben]", "not chosen", "not chosen"), heard)
    }

    private fun momentOf(event: Event, people: EventPeople) = EventWithPeople(event, people, noon).moment

    @Test
    fun namesCanOnlyBeDrawnWhenThereIsSomethingToDraw() {
        val some = EventPeople(waiting = waiting)
        assertEquals(DrawMoment.Ready, momentOf(closed, some))
        assertEquals(DrawMoment.TooEarly, momentOf(openEvent(), some))
        assertEquals(DrawMoment.NoFreeSpots, momentOf(closed.copy(takenSpots = 2, drawnAt = noon.saved()), some))
        assertEquals(DrawMoment.NobodyJoined, momentOf(closed, EventPeople()))
        assertEquals(DrawMoment.NobodyLeft, momentOf(closed.copy(drawnAt = noon.saved()), EventPeople()))
    }

    @Test
    fun aSpotThatRanOutOfTimeCountsAsFree() {
        val late = Entry("dev", "swim", status = EntryStatus.SELECTED, selectedAt = (noon - Duration.ofDays(4)).saved())
        val inTime = late.copy(userId = "eli", selectedAt = (noon - Duration.ofDays(2)).saved())
        val drawn = closed.copy(takenSpots = 2, drawnAt = noon.saved(), answerDays = 3)
        val before = EventWithPeople(drawn, EventPeople(waiting, selected = listOf(late, inTime)), noon)
        assertEquals(DrawMoment.Ready, before.moment)
        assertEquals(1, before.namesToDraw)
    }

    @Test
    fun onlyAFirstDrawCanBeForEveryone() {
        val roomy = closed.copy(spots = 5)
        assertTrue(EventWithPeople(roomy, EventPeople(waiting), noon).isForEveryone)
        assertFalse(EventWithPeople(closed, EventPeople(waiting), noon).isForEveryone)
        assertFalse(EventWithPeople(roomy.copy(drawnAt = noon.saved()), EventPeople(waiting), noon).isForEveryone)
    }
}
