package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MineViewModelTest {
    private val drawn = noon.saved()

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    /** The screen's ViewModel, with somebody looking at the screen. */
    private fun TestScope.mine(
        entries: Flow<Live<List<Entry>>>,
        vararg events: Pair<String, Live<Event?>>,
        running: Flow<Live<List<Event>>> = flowOf(Live.Here(emptyList())),
        signIn: MutableStateFlow<SignIn> = MutableStateFlow(SignIn.Done("ana")),
    ) = mine(entries, { flowOf(events.toMap().getValue(it)) }, running, signIn)

    private fun TestScope.mine(
        entries: Flow<Live<List<Entry>>>,
        eventWithId: (String) -> Flow<Live<Event?>>,
        running: Flow<Live<List<Event>>> = flowOf(Live.Here(emptyList())),
        signIn: MutableStateFlow<SignIn> = MutableStateFlow(SignIn.Done("ana")),
    ): MineViewModel {
        val signInAgain = { signIn.value = SignIn.Done("ana") }
        val noPosters = { _: String -> error("No cards in this test") }
        val model = MineViewModel(entries, eventWithId, { running }, clockFrom(noon).minutes(), signIn, signInAgain, noPosters)
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        return model
    }

    private fun entriesFor(vararg ids: String) = flowOf(Live.Here(ids.map { Entry("ana", it) }))

    private fun event(id: String) = id to Live.Here(openEvent(id))

    private val MineViewModel.live get() = state.value.cards

    private val MineViewModel.cards get() = (live as Live.Here).value

    private fun List<EventDetails>.ids() = map { it.event.id }

    @Test
    fun everyDrawIsThereWithHowItWent() = runTest {
        val picked = Entry("ana", "swim", status = EntryStatus.ENROLLED, selectedAt = drawn)
        val notPicked = Entry("ana", "chess")
        val gaveUp = Entry("ana", "disco", status = EntryStatus.CANCELLED, selectedAt = drawn, cancelledBy = CancelledBy.ENTRANT)
        val model = mine(
            flowOf(Live.Here(listOf(picked, notPicked, gaveUp))),
            "swim" to Live.Here(openEvent("swim").copy(drawnAt = drawn)),
            "chess" to Live.Here(openEvent("chess").copy(drawnAt = drawn)),
            "disco" to Live.Here(openEvent("disco").copy(drawnAt = drawn)),
        )
        assertEquals(listOf(Standing.NotPicked, Standing.Going), model.cards.joined.map { it.standing })
        assertEquals(listOf(Standing.GaveUpSpot(canUndo = true)), model.cards.earlier.map { it.standing })
    }

    @Test
    fun theEventsTheyRunAreApartFromTheOnesTheyJoined() = runTest {
        val own = openEvent("own").copy(ownerId = "ana", organizerIds = listOf("ana"))
        val helping = openEvent("helping").copy(organizerIds = listOf("olga", "ana"))
        val model = mine(entriesFor("swim"), event("swim"), running = flowOf(Live.Here(listOf(own, helping))))
        assertEquals(listOf("swim"), model.cards.joined.ids())
        assertEquals(listOf("own", "helping"), model.cards.running.ids())
        val roles = model.cards.running.map { (it.standing as Standing.Organizer).role }
        assertEquals(listOf(OrganizerRole.Owner, OrganizerRole.CoOrganizer), roles)
    }

    @Test
    fun aRemovedEventStaysInTheHistory() = runTest {
        val model = mine(entriesFor("swim"), "swim" to Live.Here(openEvent("swim").copy(removed = true)))
        assertEquals(listOf(Standing.Removed), model.cards.earlier.map { it.standing })
    }

    @Test
    fun someoneNewHasNoCards() = runTest {
        assertEquals(Live.Here(MyCards()), mine(entriesFor()).live)
    }

    @Test
    fun theScreenWaitsForEveryEvent() = runTest {
        assertEquals(Live.Loading, mine(entriesFor("swim", "chess"), event("swim"), "chess" to Live.Loading).live)
    }

    @Test
    fun theScreenWaitsForTheEventsTheyRun() = runTest {
        assertEquals(Live.Loading, mine(entriesFor("swim"), event("swim"), running = flowOf(Live.Loading)).live)
    }

    @Test
    fun oneEventThatWillNotLoadDoesNotHideTheOthers() = runTest {
        val model = mine(entriesFor("swim", "chess"), event("swim"), "chess" to Live.Failed(Problem.NoConnection))
        assertEquals(listOf("swim"), model.cards.joined.ids())
    }

    @Test
    fun withoutAConnectionTheEventsTheyRunStillShow() = runTest {
        val own = openEvent("own").copy(ownerId = "ana", organizerIds = listOf("ana"))
        val model = mine(flowOf(Live.Failed(Problem.NoConnection)), running = flowOf(Live.Here(listOf(own), isOld = true)))
        assertEquals(listOf("own"), model.cards.running.ids())
        assertEquals(true, (model.live as Live.Here).isOld)
    }

    @Test
    fun nothingSavedAndNoConnectionIsAProblem() = runTest {
        val offline = Live.Failed(Problem.NoConnection)
        assertEquals(offline, mine(flowOf(offline), running = flowOf(offline)).live)
    }

    @Test
    fun anyOtherProblemIsNotHidden() = runTest {
        val model = mine(entriesFor("swim"), event("swim"), running = flowOf(Live.Failed(Problem.SomethingElse)))
        assertEquals(Live.Failed(Problem.SomethingElse), model.live)
    }

    @Test
    fun anOldCopyOfOneEventMakesEverythingOld() = runTest {
        val old = Live.Here(openEvent("chess"), isOld = true)
        assertEquals(true, (mine(entriesFor("swim", "chess"), event("swim"), "chess" to old).live as Live.Here).isOld)
    }

    @Test
    fun anOldCopyOfTheEntriesMakesEverythingOld() = runTest {
        val entries = flowOf(Live.Here(listOf(Entry("ana", "swim")), isOld = true))
        assertEquals(true, (mine(entries, event("swim")).live as Live.Here).isOld)
    }

    @Test
    fun aNewEntryShowsUpByItself() = runTest {
        val entries = MutableStateFlow(Live.Here(listOf(Entry("ana", "swim"))))
        val model = mine(entries, event("swim"), event("chess"))
        entries.value = Live.Here(listOf(Entry("ana", "chess"), Entry("ana", "swim")))
        runCurrent()
        assertEquals(listOf("chess", "swim"), model.cards.joined.ids())
    }

    @Test
    fun anEventMovesToEarlierTheMomentItIsOver() = runTest {
        val soon = openEvent("swim").copy(startsAt = (noon + Duration.ofMinutes(1)).saved(), registrationClosesAt = noon.saved())
        val model = mine(entriesFor("swim"), "swim" to Live.Here(soon))
        assertEquals(listOf("swim"), model.cards.joined.ids())
        advanceTimeBy(Duration.ofMinutes(1).toMillis())
        runCurrent()
        assertEquals(listOf("swim"), model.cards.earlier.ids())
    }

    @Test
    fun theFilterIsOffAtFirstAndCanBeTurnedOnAndOff() = runTest {
        val model = mine(entriesFor("swim"), event("swim"))
        assertEquals(false, model.state.value.onlyWaiting)
        model.showOnlyWaiting(true)
        runCurrent()
        assertEquals(true, model.state.value.onlyWaiting)
        model.showOnlyWaiting(false)
        runCurrent()
        assertEquals(false, model.state.value.onlyWaiting)
    }

    @Test
    fun anEventStopsWaitingWhenNamesAreDrawn() = runTest {
        val swim = MutableStateFlow<Live<Event?>>(Live.Here(openEvent("swim")))
        val model = mine(entriesFor("swim"), eventWithId = { swim })
        assertEquals(listOf("swim"), model.cards.waiting.ids())
        swim.value = Live.Here(openEvent("swim").copy(drawnAt = drawn))
        runCurrent()
        assertEquals(emptyList<String>(), model.cards.waiting.ids())
    }

    @Test
    fun aPhoneThatNeverHadAConnectionSaysSoAndCanTryAgain() = runTest {
        val signIn = MutableStateFlow<SignIn>(SignIn.Working)
        val model = mine(entriesFor("swim"), event("swim"), signIn = signIn)
        signIn.value = SignIn.Failed(SignIn.Reason.NoConnection)
        runCurrent()
        assertEquals(Live.Failed(Problem.NoConnection), model.live)
        model.tryAgain()
        runCurrent()
        assertEquals(listOf("swim"), model.cards.joined.ids())
    }
}
