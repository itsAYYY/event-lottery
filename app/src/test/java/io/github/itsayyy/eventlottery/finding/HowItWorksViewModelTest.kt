package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Event
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HowItWorksViewModelTest {
    private val busy = openEvent("swim").copy(waitingCount = 48)

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    private suspend fun stateFor(me: String, event: Flow<Live<Event?>>) =
        HowItWorksViewModel(event, flowOf(me), flowOf(noon)).state.first { it.event != null }

    @Test
    fun someoneLookingAtAnEventSeesItsChances() = runTest {
        assertEquals(HowItWorksState(busy, Chances(4, 10)), stateFor("ana", flowOf(Live.Loading, Live.Here(busy))))
    }

    @Test
    fun itsOrganizerHasNoChances() = runTest {
        assertEquals(HowItWorksState(busy, chances = null), stateFor("olga", flowOf(Live.Here(busy))))
    }

    @Test
    fun anEventThatWillNotLoadIsLeftOut() = runTest {
        val model = HowItWorksViewModel(flowOf(Live.Failed(Problem.NoConnection)), flowOf("ana"), flowOf(noon))
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        assertEquals(HowItWorksState(), model.state.value)
    }
}
