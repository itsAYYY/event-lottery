package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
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

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    /** The screen's ViewModel, with somebody looking at the screen. */
    private fun TestScope.search(events: Flow<Live<List<Event>>>): SearchViewModel {
        val myEntries = flowOf(Live.Here(listOf(Entry("ana", "swim"))))
        val model = SearchViewModel(events, myEntries, clockFrom(noon).minutes())
        backgroundScope.launch { model.results.collect {} }
        runCurrent()
        return model
    }

    private fun SearchViewModel.found() = (results.value as Live.Here).value

    @Test
    fun typingNarrowsTheResults() = runTest {
        val model = search(flowOf(Live.Here(listOf(openEvent("swim"), openEvent("chess").copy(name = "Chess night")))))
        model.type("chess")
        runCurrent()
        assertEquals("chess", model.typed.value)
        assertEquals(listOf("chess"), model.found().map { it.event.id })
    }

    @Test
    fun fullEventsAndOnesNotOpenYetCanBeFoundButClosedOnesCannot() = runTest {
        val full = openEvent("full").copy(waitingListLimit = 5, waitingCount = 5)
        val soon = openEvent("soon").copy(registrationOpensAt = (noon + Duration.ofHours(1)).saved())
        val closed = openEvent("closed").copy(registrationClosesAt = noon.saved())
        assertEquals(listOf("full", "soon"), search(flowOf(Live.Here(listOf(full, soon, closed)))).found().map { it.event.id })
    }

    @Test
    fun eventsSomeoneJoinedAreMarked() = runTest {
        assertEquals(listOf(ListedEvent(openEvent("swim"), isInDraw = true)), search(flowOf(Live.Here(listOf(openEvent("swim"))))).found())
    }

    @Test
    fun whatSomeoneTypedSurvivesTryingAgain() = runTest {
        val answers = ArrayDeque(listOf(Live.Failed(Problem.SomethingElse), Live.Here(listOf(openEvent("swim"), openEvent("chess").copy(name = "Chess night")))))
        val model = search(flow { emit(answers.removeFirst()) })
        model.type("chess")
        model.tryAgain()
        runCurrent()
        assertEquals(listOf("chess"), model.found().map { it.event.id })
    }
}
