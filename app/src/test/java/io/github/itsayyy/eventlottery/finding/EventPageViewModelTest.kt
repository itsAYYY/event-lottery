package io.github.itsayyy.eventlottery.finding

import com.google.firebase.firestore.GeoPoint
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.draw.AnswerResult
import io.github.itsayyy.eventlottery.organizing.Saving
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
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
        poster: Flow<Live<Poster?>> = flow { error("This event has no poster") },
        comments: Flow<Live<List<Comment>>> = flowOf(Live.Loading),
        join: suspend (GeoPoint?) -> JoinResult = { error("Nobody taps join in this test") },
        leave: suspend () -> LeaveResult = { error("Nobody taps leave in this test") },
        answer: suspend () -> AnswerResult = { error("Nobody answers in this test") },
        findPhone: suspend () -> GeoPoint? = { error("Nobody asked where the phone is") },
        stopHelping: suspend () -> Saving = { error("Nobody stops helping in this test") },
        signIn: MutableStateFlow<SignIn> = MutableStateFlow(SignIn.Done("ana")),
    ): EventPageViewModel {
        val signInAgain = { signIn.value = SignIn.Done("ana") }
        val changes = EventPageChanges(join, leave, answer, answer, answer, findPhone, sendConfirmation = {}, stopHelping, signInAgain)
        val model = EventPageViewModel(event, entry, poster, comments, signIn, clockFrom(noon).minutes(), changes)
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

    @Test
    fun joiningWithALocationFindsThePhoneFirst() = runTest {
        val places = mutableListOf<GeoPoint?>()
        val here = CompletableDeferred<GeoPoint?>()
        val model = page(join = { places += it; JoinResult.Joined }, findPhone = { here.await() })
        model.joinWithLocation()
        runCurrent()
        assertEquals(Action.FindingPhone, model.state.value.action)
        here.complete(GeoPoint(53.5, -113.5))
        runCurrent()
        assertEquals(listOf(GeoPoint(53.5, -113.5)), places)
    }

    @Test
    fun aPhoneThatCannotBeFoundDoesNotJoin() = runTest {
        val model = page(findPhone = { null })
        model.joinWithLocation()
        runCurrent()
        assertEquals(Action.CouldNotFindPhone, model.state.value.action)
    }

    @Test
    fun anAnswerThatDidNotWorkSaysWhy() = runTest {
        val model = page(answer = { AnswerResult.TooLate })
        model.accept()
        runCurrent()
        assertEquals(Action.CouldNotAnswer(AnswerResult.TooLate), model.state.value.action)
    }

    @Test
    fun thePageWaitsForThePoster() = runTest {
        val poster = MutableStateFlow<Live<Poster?>>(Live.Loading)
        val model = page(event = flowOf(Live.Here(swim.copy(hasPoster = true))), poster = poster)
        assertEquals(Live.Loading, model.state.value.details)
        poster.value = Live.Here(Poster("swim"))
        runCurrent()
        assertEquals("swim", (model.state.value.details as Live.Here).value?.poster?.eventId)
    }

    @Test
    fun aPosterThatWillNotLoadDoesNotHideTheEvent() = runTest {
        val broken = flowOf(Live.Failed(Problem.SomethingElse))
        val model = page(event = flowOf(Live.Here(swim.copy(hasPoster = true))), poster = broken)
        assertEquals(Standing.NotIn(Registration.Open), model.standing)
    }

    @Test
    fun commentsThatWillNotLoadDoNotHideTheEvent() = runTest {
        val model = page(comments = flowOf(Live.Failed(Problem.SomethingElse)))
        assertEquals(Live.Failed(Problem.SomethingElse), model.state.value.comments)
        assertEquals(Standing.NotIn(Registration.Open), model.standing)
    }

    @Test
    fun aPhoneThatNeverHadAConnectionSaysSoAndCanTryAgain() = runTest {
        val signIn = MutableStateFlow<SignIn>(SignIn.Working)
        val model = page(signIn = signIn)
        assertEquals(Live.Loading, model.state.value.details)
        signIn.value = SignIn.Failed(SignIn.Reason.NoConnection)
        runCurrent()
        assertEquals(Live.Failed(Problem.NoConnection), model.state.value.details)
        model.tryAgain()
        runCurrent()
        assertEquals(Standing.NotIn(Registration.Open), model.standing)
    }

    @Test
    fun aPageOpenedAfterSigningInFailedSaysSo() = runTest {
        val model = page(signIn = MutableStateFlow(SignIn.Failed(SignIn.Reason.NoConnection)))
        assertEquals(Live.Failed(Problem.NoConnection), model.state.value.details)
    }

    @Test
    fun thePageFollowsWhoeverLogsIn() = runTest {
        val signIn = MutableStateFlow<SignIn>(SignIn.Done("ana"))
        val model = page(signIn = signIn)
        signIn.value = SignIn.Done("olga")
        runCurrent()
        assertEquals(Standing.Organizer(OrganizerRole.Owner, canTakeDown = true), model.standing)
    }

    @Test
    fun aCoOrganizerWhoStopsIsDoneHere() = runTest {
        val model = page(stopHelping = { Saving.Done })
        model.stopHelping()
        runCurrent()
        assertEquals(Action.StoppedHelping, model.state.value.action)
    }

    @Test
    fun stoppingThatDidNotWorkSaysWhy() = runTest {
        val model = page(stopHelping = { Saving.Failed(Saving.Reason.NoConnection) })
        model.stopHelping()
        runCurrent()
        assertEquals(Action.CouldNotStopHelping(Saving.Reason.NoConnection), model.state.value.action)
    }
}
