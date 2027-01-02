package io.github.itsayyy.eventlottery.draw

import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.clockFrom
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.profile.SignIn
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PeopleViewModelTest {
    private val event = MutableStateFlow<Live<Event?>>(Live.Here(openEvent()))
    private val people = MutableStateFlow<Live<EventPeople>>(Live.Here(EventPeople()))
    private val ana = entryOf("Ana")
    private val ben = entryOf("Ben")

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    private fun TestScope.lists(cancel: suspend (String) -> CancelResult = { error("Nobody is cancelled in this test") }): PeopleViewModel {
        val model = PeopleViewModel(event, people, MutableStateFlow(SignIn.Done("olga")), clockFrom(noon).minutes(), cancel, signInAgain = {})
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        return model
    }

    @Test
    fun takingBackASpotSaysHowItWentUntilSomeoneReadIt() = runTest {
        val model = lists(cancel = { CancelResult.AlreadyAccepted })
        model.takeBack(ana)
        runCurrent()
        assertEquals(TakingBack(ana, CancelResult.AlreadyAccepted), model.state.value.takingBack)
        model.dismissResult()
        runCurrent()
        assertEquals(null, model.state.value.takingBack)
    }

    @Test
    fun onlyOneSpotIsTakenBackAtATime() = runTest {
        val asked = mutableListOf<String>()
        val answer = CompletableDeferred<CancelResult>()
        val model = lists(cancel = { asked += it; answer.await() })
        model.takeBack(ana)
        model.takeBack(ben)
        model.dismissResult()
        runCurrent()
        assertEquals(listOf("ana"), asked)
        assertEquals(TakingBack(ana), model.state.value.takingBack)
    }

    @Test
    fun theListsAreOldWhenEitherPartIs() = runTest {
        people.value = Live.Here(EventPeople(waiting = listOf(ana)), isOld = true)
        assertEquals(true, (lists().state.value.everything as Live.Here).isOld)
    }

    @Test
    fun peopleThatWillNotLoadAreAProblem() = runTest {
        people.value = Live.Failed(Problem.NotAllowed)
        assertEquals(Live.Failed(Problem.NotAllowed), lists().state.value.everything)
    }
}
