package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
class WhatsOnViewModelTest {
    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    /** The screen's ViewModel, with somebody looking at the screen. */
    private fun TestScope.whatsOn(
        events: Flow<Live<List<Event>>>,
        entries: Flow<Live<List<Entry>>> = flowOf(Live.Here(emptyList())),
    ): WhatsOnViewModel {
        val model = WhatsOnViewModel(events, entries, clockFrom(noon).minutes())
        backgroundScope.launch { model.events.collect {} }
        runCurrent()
        return model
    }

    private fun WhatsOnViewModel.shownIds() = (events.value as Live.Here).value.map { it.event.id }

    @Test
    fun showsOnlyEventsPeopleCanJoinNow() = runTest {
        val open = openEvent("open")
        val notOpenYet = openEvent("soon").copy(registrationOpensAt = (noon + Duration.ofMinutes(1)).saved())
        val full = openEvent("full").copy(waitingListLimit = 5, waitingCount = 5)
        val closed = openEvent("closed").copy(registrationClosesAt = noon.saved())
        assertEquals(listOf("open"), whatsOn(flowOf(Live.Here(listOf(open, notOpenYet, full, closed)))).shownIds())
    }

    @Test
    fun anEventAppearsTheMomentItOpens() = runTest {
        val soon = openEvent("soon").copy(registrationOpensAt = (noon + Duration.ofMinutes(2)).saved())
        val model = whatsOn(flowOf(Live.Here(listOf(soon))))
        advanceTimeBy(Duration.ofMinutes(2).toMillis())
        assertEquals(emptyList<String>(), model.shownIds())
        runCurrent()
        assertEquals(listOf("soon"), model.shownIds())
    }

    @Test
    fun anEventDisappearsTheMomentItCloses() = runTest {
        val closing = openEvent("closing").copy(registrationClosesAt = (noon + Duration.ofMinutes(2)).saved())
        val model = whatsOn(flowOf(Live.Here(listOf(closing))))
        advanceTimeBy(Duration.ofMinutes(2).toMillis())
        assertEquals(listOf("closing"), model.shownIds())
        runCurrent()
        assertEquals(emptyList<String>(), model.shownIds())
    }

    @Test
    fun eventsSomeoneJoinedAreMarked() = runTest {
        val events = Live.Here(listOf(openEvent("swim"), openEvent("chess")))
        val model = whatsOn(flowOf(events), flowOf(Live.Here(listOf(Entry("ana", "swim")))))
        assertEquals(
            Live.Here(listOf(ListedEvent(openEvent("swim"), isInDraw = true), ListedEvent(openEvent("chess"), isInDraw = false))),
            model.events.value,
        )
    }

    @Test
    fun aFullEventStaysForPeopleWhoAreInIt() = runTest {
        val full = openEvent("swim").copy(waitingListLimit = 5, waitingCount = 5)
        val model = whatsOn(flowOf(Live.Here(listOf(full))), flowOf(Live.Here(listOf(Entry("ana", "swim")))))
        assertEquals(listOf("swim"), model.shownIds())
    }

    @Test
    fun theListWaitsUntilItKnowsWhatSomeoneJoined() = runTest {
        val model = whatsOn(flowOf(Live.Here(listOf(openEvent("swim")))), flowOf(Live.Loading))
        assertEquals(Live.Loading, model.events.value)
    }

    @Test
    fun theListStillShowsWhenTheEntriesFail() = runTest {
        val model = whatsOn(flowOf(Live.Here(listOf(openEvent("swim")))), flowOf(Live.Failed(Problem.SomethingElse)))
        assertEquals(listOf("swim"), model.shownIds())
    }

    @Test
    fun tryingAgainAsksTheDatabaseAgain() = runTest {
        val answers = ArrayDeque(listOf(Live.Failed(Problem.SomethingElse), Live.Here(listOf(openEvent("swim")))))
        val model = whatsOn(flow { emit(answers.removeFirst()) })
        assertEquals(Live.Failed(Problem.SomethingElse), model.events.first())
        model.tryAgain()
        runCurrent()
        assertEquals(listOf("swim"), model.shownIds())
    }
}
