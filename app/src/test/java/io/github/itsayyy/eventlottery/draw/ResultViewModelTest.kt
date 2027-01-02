package io.github.itsayyy.eventlottery.draw

import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Action
import io.github.itsayyy.eventlottery.finding.LeaveResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.Standing
import io.github.itsayyy.eventlottery.finding.clockFrom
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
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
class ResultViewModelTest {
    private val drawnAt = (noon - Duration.ofHours(1)).saved()
    private val drawn = openEvent().copy(registrationClosesAt = drawnAt, drawnAt = drawnAt, drawnFrom = 52, drawnNames = 20)
    private val waiting = Entry("ana", "swim", joinedAt = (noon - Duration.ofDays(1)).saved())
    private val picked = waiting.copy(status = EntryStatus.SELECTED, selectedAt = drawnAt)

    private val event = MutableStateFlow<Live<Event?>>(Live.Here(drawn))
    private val entry = MutableStateFlow<Live<Entry?>>(Live.Here(picked))
    private val turned = mutableListOf<DrawnCard>()

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    /** The result's ViewModel, with somebody looking at it. Turning the card is saved the way the phone does. */
    private fun TestScope.result(
        answer: suspend () -> AnswerResult = { error("Nobody answers in this test") },
        leave: suspend () -> LeaveResult = { error("Nobody leaves in this test") },
    ): ResultViewModel {
        val changes = ResultChanges(
            turnedOver = { from, card ->
                turned += card
                entry.value = Live.Here(from.copy(seenDrawAt = card.draw))
            },
            accept = answer,
            decline = answer,
            undo = answer,
            leave = leave,
            signInAgain = {},
        )
        val noPoster = flow<Live<Nothing?>> { error("This event has no poster") }
        val model = ResultViewModel(event, entry, noPoster, MutableStateFlow(SignIn.Done("ana")), clockFrom(noon).minutes(), changes)
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        return model
    }

    private val ResultViewModel.details get() = (state.value.result as Live.Here).value

    @Test
    fun theCardWaitsUntilSomeoneTurnsIt() = runTest {
        val model = result()
        assertFalse(model.details!!.isTurned)
        assertEquals(Standing.ResultReady, model.details!!.standing)
        assertEquals(emptyList<DrawnCard>(), turned)
    }

    @Test
    fun turningTheCardIsSavedAndTheResultStays() = runTest {
        val model = result()
        val card = model.details!!.card
        model.turnOver()
        runCurrent()
        assertEquals(listOf(card), turned)
        assertEquals(card, model.details!!.card)
        assertTrue(model.details!!.isTurned)
        assertEquals(Standing.Picked(card.answerBy), model.details!!.standing)
    }

    @Test
    fun theResultIsStillThereAfterAnswering() = runTest {
        val model = result(answer = {
            entry.value = Live.Here((entry.value as Live.Here).value!!.copy(status = EntryStatus.ENROLLED))
            AnswerResult.Saved
        })
        model.turnOver()
        model.accept()
        runCurrent()
        assertEquals(Standing.Going, model.details!!.standing)
        assertTrue(model.details!!.card.hasSpot)
        assertEquals(Action.None, model.state.value.action)
    }

    @Test
    fun anAnswerWithoutAConnectionSaysSo() = runTest {
        val model = result(answer = { AnswerResult.NoConnection })
        model.turnOver()
        model.accept()
        runCurrent()
        assertEquals(Action.CouldNotAnswer(AnswerResult.NoConnection), model.state.value.action)
    }

    @Test
    fun theResultIsStillThereAfterLeavingTheDraw() = runTest {
        entry.value = Live.Here(waiting)
        val model = result(leave = {
            entry.value = Live.Here(null)
            LeaveResult.Left
        })
        model.turnOver()
        model.leave()
        runCurrent()
        assertFalse(model.details!!.card.hasSpot)
        assertTrue(model.details!!.standing is Standing.NotIn)
    }

    @Test
    fun anotherDrawWhileTheyAreLookingBringsAnotherCard() = runTest {
        entry.value = Live.Here(waiting)
        val model = result()
        model.turnOver()
        runCurrent()
        val first = model.details!!.card
        event.value = Live.Here(drawn.copy(drawnAt = noon.saved(), drawnFrom = 32, drawnNames = 1))
        runCurrent()
        assertEquals("the one they turned stays", first, model.details!!.card)
        assertEquals(Standing.ResultReady, model.details!!.standing)
        model.takeNextCard()
        runCurrent()
        assertEquals(noon.saved(), model.details!!.card.draw)
        assertFalse(model.details!!.isTurned)
    }

    @Test
    fun withNothingToTurnOverThereIsNoResult() = runTest {
        entry.value = Live.Here(picked.copy(seenDrawAt = drawnAt))
        assertEquals(null, result().details)
        entry.value = Live.Here(null)
        runCurrent()
        assertEquals(null, result().details)
    }

    @Test
    fun aProblemIsNotTheSameAsNoResult() = runTest {
        entry.value = Live.Failed(Problem.NoConnection)
        assertEquals(Live.Failed(Problem.NoConnection), result().state.value.result)
    }
}
