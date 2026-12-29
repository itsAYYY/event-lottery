package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
class MineViewModelTest {
    private val drawn = noon.saved()

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    /** The screen's ViewModel, with somebody looking at the screen. */
    private fun TestScope.mine(entries: Flow<Live<List<Entry>>>, vararg events: Pair<String, Live<Event?>>): MineViewModel {
        val model = MineViewModel(entries, { flowOf(events.toMap().getValue(it)) }, clockFrom(noon).minutes())
        backgroundScope.launch { model.shown.collect {} }
        runCurrent()
        return model
    }

    private fun entriesFor(vararg ids: String) = flowOf(Live.Here(ids.map { Entry("ana", it) }))

    private fun event(id: String) = id to Live.Here(openEvent(id))

    private fun MineViewModel.standings() = (history.value as Live.Here).value.map { it.event.id to it.standing }

    private fun MineViewModel.listed() = (shown.value as Live.Here).value.map { it.event.id }

    @Test
    fun historyHasEveryDrawPickedOrNot() = runTest {
        val picked = Entry("ana", "swim", status = EntryStatus.ENROLLED, selectedAt = drawn)
        val notPicked = Entry("ana", "chess")
        val gaveUp = Entry("ana", "disco", status = EntryStatus.CANCELLED, selectedAt = drawn, cancelledBy = CancelledBy.ENTRANT)
        val model = mine(
            flowOf(Live.Here(listOf(picked, notPicked, gaveUp))),
            "swim" to Live.Here(openEvent("swim").copy(drawnAt = drawn)),
            "chess" to Live.Here(openEvent("chess").copy(drawnAt = drawn)),
            "disco" to Live.Here(openEvent("disco").copy(drawnAt = drawn)),
        )
        val expected = listOf("swim" to Standing.Going, "chess" to Standing.NotPicked, "disco" to Standing.GaveUpSpot(canUndo = true))
        assertEquals(expected, model.standings())
    }

    @Test
    fun aRemovedEventStaysInTheHistory() = runTest {
        val model = mine(entriesFor("swim"), "swim" to Live.Here(openEvent("swim").copy(removed = true)))
        assertEquals(listOf("swim" to Standing.Removed), model.standings())
    }

    @Test
    fun someoneWhoNeverJoinedHasAnEmptyHistory() = runTest {
        assertEquals(Live.Here(emptyList<EventDetails>()), mine(entriesFor()).history.value)
    }

    @Test
    fun historyWaitsForEveryEvent() = runTest {
        assertEquals(Live.Loading, mine(entriesFor("swim", "chess"), event("swim"), "chess" to Live.Loading).history.value)
    }

    @Test
    fun oneEventThatWillNotLoadDoesNotHideTheOthers() = runTest {
        val model = mine(entriesFor("swim", "chess"), event("swim"), "chess" to Live.Failed(Problem.NoConnection))
        assertEquals(listOf("swim"), model.standings().map { it.first })
    }

    @Test
    fun noEventsLoadingIsAProblem() = runTest {
        val model = mine(entriesFor("swim"), "swim" to Live.Failed(Problem.NoConnection))
        assertEquals(Live.Failed(Problem.NoConnection), model.history.value)
    }

    @Test
    fun noEntriesLoadingIsAProblem() = runTest {
        assertEquals(Live.Failed(Problem.NoConnection), mine(flowOf(Live.Failed(Problem.NoConnection))).history.value)
    }

    @Test
    fun anOldCopyOfOneEventMakesTheHistoryOld() = runTest {
        val old = Live.Here(openEvent("chess"), isOld = true)
        assertEquals(true, (mine(entriesFor("swim", "chess"), event("swim"), "chess" to old).history.value as Live.Here).isOld)
    }

    @Test
    fun anOldCopyOfTheEntriesMakesTheHistoryOld() = runTest {
        val entries = flowOf(Live.Here(listOf(Entry("ana", "swim")), isOld = true))
        assertEquals(true, (mine(entries, event("swim")).history.value as Live.Here).isOld)
    }

    @Test
    fun aNewEntryShowsUpByItself() = runTest {
        val entries = MutableStateFlow(Live.Here(listOf(Entry("ana", "swim"))))
        val model = mine(entries, event("swim"), event("chess"))
        entries.value = Live.Here(listOf(Entry("ana", "chess"), Entry("ana", "swim")))
        runCurrent()
        assertEquals(listOf("chess", "swim"), model.standings().map { it.first })
    }

    @Test
    fun waitingOnTheDrawIsOffAtFirst() = runTest {
        val model = mine(entriesFor("chess", "swim"), "chess" to Live.Here(openEvent("chess").copy(drawnAt = drawn)), event("swim"))
        assertEquals(false, model.onlyWaiting.value)
        assertEquals(listOf("chess", "swim"), model.listed())
    }

    @Test
    fun waitingOnTheDrawHasOpenAndClosedEventsWithNoNamesDrawn() = runTest {
        val closed = openEvent("closed").copy(registrationClosesAt = noon.saved())
        val drawnAlready = openEvent("drawn").copy(registrationClosesAt = noon.saved(), drawnAt = drawn)
        val model = mine(
            entriesFor("open", "closed", "drawn"),
            event("open"),
            "closed" to Live.Here(closed),
            "drawn" to Live.Here(drawnAlready),
        )
        model.showOnlyWaiting(true)
        runCurrent()
        assertEquals(true, model.onlyWaiting.value)
        assertEquals(listOf("open", "closed"), model.listed())
    }

    @Test
    fun aRemovedEventIsNotWaitingOnTheDraw() = runTest {
        val model = mine(entriesFor("swim"), "swim" to Live.Here(openEvent("swim").copy(removed = true)))
        model.showOnlyWaiting(true)
        runCurrent()
        assertEquals(emptyList<String>(), model.listed())
    }

    @Test
    fun anEventLeavesTheFilterWhenNamesAreDrawn() = runTest {
        val swim = MutableStateFlow<Live<Event?>>(Live.Here(openEvent("swim")))
        val model = MineViewModel(entriesFor("swim"), { swim }, clockFrom(noon).minutes())
        backgroundScope.launch { model.shown.collect {} }
        model.showOnlyWaiting(true)
        runCurrent()
        assertEquals(listOf("swim"), model.listed())
        swim.value = Live.Here(openEvent("swim").copy(drawnAt = drawn))
        runCurrent()
        assertEquals(emptyList<String>(), model.listed())
    }

    @Test
    fun turningTheFilterOffBringsEverythingBack() = runTest {
        val model = mine(entriesFor("chess"), "chess" to Live.Here(openEvent("chess").copy(drawnAt = drawn)))
        model.showOnlyWaiting(true)
        runCurrent()
        model.showOnlyWaiting(false)
        runCurrent()
        assertEquals(listOf("chess"), model.listed())
    }

    @Test
    fun aProblemStillShowsWithTheFilterOn() = runTest {
        val model = mine(flowOf(Live.Failed(Problem.NoConnection)))
        model.showOnlyWaiting(true)
        runCurrent()
        assertEquals(Live.Failed(Problem.NoConnection), model.shown.value)
    }
}
