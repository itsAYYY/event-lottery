package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventPageViewModelTest {
    private val swim = openEvent()
    private val notIn = MutableStateFlow<Live<Entry?>>(Live.Here(null))

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    /** The page's ViewModel, with somebody looking at the page. */
    private fun TestScope.page(
        event: Flow<Live<Event?>> = flowOf(Live.Here(swim)),
        entry: Flow<Live<Entry?>> = notIn,
        join: suspend () -> JoinResult = { error("Nobody taps join in this test") },
        leave: suspend () -> LeaveResult = { error("Nobody taps leave in this test") },
    ): EventPageViewModel {
        val model = EventPageViewModel(event, entry, flowOf("ana"), clockFrom(noon).minutes(), { join() }, leave)
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        return model
    }

    private val EventPageViewModel.standing get() = (state.value.details as Live.Here).value?.standing

    @Test
    fun joiningChangesWhereSomeoneStands() = runTest {
        val model = page(join = { JoinResult.Joined.also { notIn.value = Live.Here(Entry("ana", "swim")) } })
        assertEquals(Standing.NotIn(Registration.Open), model.standing)
        model.join()
        runCurrent()
        assertEquals(Standing.InDraw(canComeBack = true), model.standing)
        assertEquals(Action.None, model.state.value.action)
    }

    @Test
    fun tappingJoinTwiceJoinsOnce() = runTest {
        var joins = 0
        val answer = CompletableDeferred<JoinResult>()
        val model = page(join = { joins++; answer.await() })
        model.join()
        runCurrent()
        assertEquals(Action.Working, model.state.value.action)
        model.join()
        runCurrent()
        assertEquals(1, joins)
    }

    @Test
    fun alreadyBeingInIsNotAProblem() = runTest {
        val model = page(join = { JoinResult.AlreadyIn })
        model.join()
        runCurrent()
        assertEquals(Action.None, model.state.value.action)
    }

    @Test
    fun dismissingDoesNotStopAJoinThatIsStillGoing() = runTest {
        val model = page(join = { CompletableDeferred<JoinResult>().await() })
        model.join()
        model.dismissProblem()
        runCurrent()
        assertEquals(Action.Working, model.state.value.action)
    }

    @Test
    fun aJoinThatDidNotWorkSaysWhyUntilItIsDismissed() = runTest {
        val model = page(join = { JoinResult.Full })
        model.join()
        runCurrent()
        assertEquals(Action.CouldNotJoin(JoinResult.Full), model.state.value.action)
        model.dismissProblem()
        runCurrent()
        assertEquals(Action.None, model.state.value.action)
    }

    @Test
    fun leavingThatDidNotWorkSaysWhy() = runTest {
        val model = page(leave = { LeaveResult.AlreadyPicked })
        model.leave()
        runCurrent()
        assertEquals(Action.CouldNotLeave(LeaveResult.AlreadyPicked), model.state.value.action)
    }

    @Test
    fun thePageWaitsUntilItKnowsWhetherSomeoneIsIn() = runTest {
        assertEquals(Live.Loading, page(entry = flowOf(Live.Loading)).state.value.details)
    }

    @Test
    fun anOldCodeLeadsToNoEvent() = runTest {
        assertEquals(Live.Here(null), page(event = flowOf(Live.Here(null))).state.value.details)
    }

    @Test
    fun aSavedCopyIsStillMarkedAsOld() = runTest {
        val details = page(event = flowOf(Live.Here(swim, isOld = true))).state.value.details
        assertEquals(Live.Here(EventDetails(swim, Standing.NotIn(Registration.Open)), isOld = true), details)
    }

    @Test
    fun joiningClosesWhileSomeoneIsLooking() = runTest {
        val closing = swim.copy(registrationClosesAt = (noon + Duration.ofMinutes(1)).saved())
        val model = page(event = flowOf(Live.Here(closing)))
        assertEquals(Standing.NotIn(Registration.Open), model.standing)
        advanceTimeBy(Duration.ofMinutes(1).toMillis())
        runCurrent()
        assertEquals(Standing.NotIn(Registration.Closed), model.standing)
    }

    @Test
    fun tryingAgainAsksTheDatabaseAgain() = runTest {
        val answers = ArrayDeque(listOf(Live.Failed(Problem.SomethingElse), Live.Here(swim)))
        val model = page(event = flow { emit(answers.removeFirst()) })
        assertEquals(Live.Failed(Problem.SomethingElse), model.state.value.details)
        model.tryAgain()
        runCurrent()
        assertEquals(Standing.NotIn(Registration.Open), model.standing)
    }
}
