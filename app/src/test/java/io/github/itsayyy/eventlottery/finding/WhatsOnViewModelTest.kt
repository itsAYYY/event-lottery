package io.github.itsayyy.eventlottery.finding

import com.google.firebase.firestore.GeoPoint
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.EventForm
import io.github.itsayyy.eventlottery.organizing.FormStep
import io.github.itsayyy.eventlottery.organizing.KeptDraft
import io.github.itsayyy.eventlottery.profile.Account
import io.github.itsayyy.eventlottery.profile.SignIn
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WhatsOnViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var signInsAgain = 0
    private val main = StandardTestDispatcher()
    private val drafts by lazy { DraftStore(folder.root, main) }
    private val halfway = KeptDraft("new", EventForm(name = "Kite day"), FormStep.entries.first())

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(main)

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    /** The screen's ViewModel, with somebody looking at the screen. */
    private fun TestScope.whatsOn(
        events: Flow<Live<List<Event>>>,
        entries: Flow<Live<List<Entry>>> = flowOf(Live.Here(emptyList())),
        signIn: Flow<SignIn> = flowOf(SignIn.Done("ana")),
        join: suspend (String, GeoPoint?) -> JoinResult = { _, _ -> error("Nobody joins in this test") },
        leave: suspend (String) -> LeaveResult = { error("Nobody leaves in this test") },
        findPhone: suspend () -> GeoPoint? = { error("Nobody asked where the phone is") },
    ): WhatsOnViewModel {
        val changes = WhatsOnChanges(join, leave, findPhone, sendConfirmation = {}, signInAgain = { signInsAgain++ })
        val model = WhatsOnViewModel(events, entries, clockFrom(noon).minutes(), signIn, drafts, changes, poster = { error("No cards in this test") })
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        return model
    }

    private val WhatsOnViewModel.events get() = state.value.events

    private fun WhatsOnViewModel.shownIds() = (events as Live.Here).value.map { it.event.id }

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
            model.events,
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
        assertEquals(Live.Loading, model.events)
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
        assertEquals(Live.Failed(Problem.SomethingElse), model.events)
        model.tryAgain()
        runCurrent()
        assertEquals(listOf("swim"), model.shownIds())
    }

    @Test
    fun eventsSomeoneRunsSayWhatTheyDo() = runTest {
        val own = openEvent("own").copy(ownerId = "ana", organizerIds = listOf("ana"))
        val helping = openEvent("helping").copy(organizerIds = listOf("olga", "ana"))
        val model = whatsOn(flowOf(Live.Here(listOf(own, helping, openEvent("other")))))
        val roles = (model.events as Live.Here).value.map { it.role }
        assertEquals(listOf(OrganizerRole.Owner, OrganizerRole.CoOrganizer, null), roles)
    }

    @Test
    fun joiningIsAboutOneEventAndOneAtATime() = runTest {
        val joined = mutableListOf<String>()
        val answer = CompletableDeferred<JoinResult>()
        val model = whatsOn(flowOf(Live.Here(listOf(openEvent("swim")))), join = { id, _ -> joined += id; answer.await() })
        model.join("swim")
        model.join("chess")
        runCurrent()
        assertEquals(Action.Working to "swim", model.state.value.run { action to actingOn })
        answer.complete(JoinResult.Full)
        runCurrent()
        assertEquals(Action.CouldNotJoin(JoinResult.Full) to "swim", model.state.value.run { action to actingOn })
        assertEquals(listOf("swim"), joined)
    }

    @Test
    fun aLocationIsFoundBeforeJoining() = runTest {
        val here = GeoPoint(53.5, -113.5)
        val places = mutableListOf<GeoPoint?>()
        val model = whatsOn(flowOf(Live.Here(emptyList())), join = { _, place -> places += place; JoinResult.Joined }, findPhone = { here })
        model.joinWithLocation("swim")
        runCurrent()
        assertEquals(listOf(here), places)
    }

    @Test
    fun anUnfinishedEventShowsUpOnlyForWhoeverStartedIt() = runTest {
        drafts.keep("ana", halfway)
        val me = MutableStateFlow<SignIn>(SignIn.Done("ana"))
        val model = whatsOn(flowOf(Live.Here(emptyList())), signIn = me)
        model.lookForUnfinishedEvent()
        runCurrent()
        assertEquals(true, model.state.value.hasUnfinishedEvent)
        me.value = SignIn.Done("ben")
        runCurrent()
        assertEquals(false, model.state.value.hasUnfinishedEvent)
    }

    @Test
    fun anUnfinishedEventThatWasThrownAwayCanComeBack() = runTest {
        drafts.keep("ana", halfway)
        val model = whatsOn(flowOf(Live.Here(emptyList())))
        model.lookForUnfinishedEvent()
        runCurrent()

        model.throwUnfinishedEventAway()
        runCurrent()
        assertEquals(false, model.state.value.hasUnfinishedEvent)
        assertEquals(null, drafts.read("ana"))

        model.bringUnfinishedEventBack()
        runCurrent()
        assertEquals(true, model.state.value.hasUnfinishedEvent)
        assertEquals(halfway, drafts.read("ana"))
    }

    @Test
    fun withoutAnIdYetTheListSaysWhy() = runTest {
        val signIn = MutableStateFlow<SignIn>(SignIn.Working)
        val model = whatsOn(flowOf(Live.Here(listOf(openEvent("swim")))), signIn = signIn)
        assertEquals(Live.Loading, model.events)
        signIn.value = SignIn.Failed(SignIn.Reason.NoConnection)
        runCurrent()
        assertEquals(Live.Failed(Problem.NoConnection), model.events)
        model.tryAgain()
        assertEquals(1, signInsAgain)
        signIn.value = SignIn.Done("ana")
        runCurrent()
        assertEquals(listOf("swim"), model.shownIds())
    }

    @Test
    fun confirmingAnEmailDoesNotLoadTheListAgain() = runTest {
        var loads = 0
        val signIn = MutableStateFlow<SignIn>(SignIn.Done("ana"))
        val model = whatsOn(flow { loads++; emit(Live.Here(listOf(openEvent("swim")))) }, signIn = signIn)
        signIn.value = SignIn.Done("ana", Account("ana@example.com", isConfirmed = true))
        runCurrent()
        assertEquals(true, model.state.value.account?.isConfirmed)
        assertEquals(1, loads)
    }
}
