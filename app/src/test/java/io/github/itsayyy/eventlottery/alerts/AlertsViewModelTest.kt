package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.JoinResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.organizing.HandoverAnswer
import io.github.itsayyy.eventlottery.profile.SignIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What happens after someone taps something in the list of alerts. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AlertsViewModelTest {
    private val invited = row("invite", News.Invited(byOwner = true))
    private val going = row("going", News.Going)
    private val message = row("message", News.Message("Bring a towel."))
    private val rows = MutableStateFlow<Live<List<AlertRow>>>(Live.Here(listOf(invited, going, message)))
    private val nudge = Nudge.DrawNames(swim, people = 4)
    private val removedNudges = RemovedNudges(RuntimeEnvironment.getApplication())

    private var joinResult = JoinResult.Joined
    private val helpResults = ArrayDeque<HelpResult>()
    private val agreements = mutableListOf<HelpResult?>()
    private val refused = mutableListOf<String>()
    private val deleted = mutableListOf<String>()
    private val read = mutableListOf<String>()

    private fun row(key: String, news: News) =
        AlertRow(key, news, "swim", "Learn to swim", swim, null, now, isNew = true, listOf(Alert(key, AlertKind.MESSAGE, "swim")))

    @Before
    fun useTestTime() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun stopTestTime() = Dispatchers.resetMain()

    private fun TestScope.model(): AlertsViewModel {
        val model = AlertsViewModel(
            news = rows,
            nudges = flowOf(listOf(nudge)),
            profile = flowOf(Live.Here(Profile("Ana"))),
            signedIn = flowOf(SignIn.Done("ana")),
            posterOf = { flowOf() },
            changes = AlertChanges(
                join = { _, _ -> joinResult },
                decline = { DeclineResult.NoConnection },
                takeBackNo = { TakeBackResult.OpenAgain },
                helpOrganize = { _, agreedTo ->
                    agreements += agreedTo
                    helpResults.removeFirst()
                },
                takeOver = { HandoverAnswer.NowOwner },
                refuseEvent = { eventId ->
                    refused += eventId
                    HandoverAnswer.SaidNo
                },
                markAsRead = { alerts -> read += alerts.map { it.id } },
                remove = { alerts -> deleted += alerts.map { it.id } },
                removedNudges = removedNudges,
                setWantsNotifications = {},
                findPhone = { null },
                sendConfirmation = {},
            ),
            lasting = backgroundScope,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
        return model
    }

    private val AlertsViewModel.list get() = (state.value.list as Live.Here).value
    private val AlertsViewModel.note get() = state.value.doing.note
    private fun keys(rows: List<AlertRow>) = rows.map { it.key }

    @Test
    fun whatNeedsAnAnswerComesFirst() = runTest(UnconfinedTestDispatcher()) {
        val list = model().list
        assertEquals(listOf("invite"), keys(list.waiting))
        assertEquals(listOf(nudge.id), keys(list.suggestions))
        assertEquals(listOf("going", "message"), keys(list.earlier))
    }

    @Test
    fun anAnsweredAlertStaysInPlaceUntilTheyComeBack() = runTest(UnconfinedTestDispatcher()) {
        val model = model()
        model.join(invited)
        rows.value = Live.Here(listOf(invited.copy(news = News.InDraw), going, message))
        assertEquals(listOf("invite"), keys(model.list.waiting))
        model.arrive()
        assertEquals(emptyList<String>(), keys(model.list.waiting))
    }

    @Test
    fun removedAlertsAreOnlyDeletedWhenUndoIsGone() = runTest(UnconfinedTestDispatcher()) {
        val model = model()
        model.remove(listOf(going, message))
        assertEquals(emptyList<String>(), keys(model.list.earlier))
        val note = Note.Removed(listOf("going", "message"))
        assertEquals(note, model.note)
        assertEquals("while there's Undo", emptyList<String>(), deleted)
        model.forget(note)
        assertEquals(listOf("going", "message"), deleted)
        assertNull(model.note)
    }

    @Test
    fun undoBringsThemBackAndDeletesNothing() = runTest(UnconfinedTestDispatcher()) {
        val model = model()
        model.remove(listOf(going))
        val note = checkNotNull(model.note)
        model.undoRemove()
        assertEquals(listOf("going", "message"), keys(model.list.earlier))
        model.forget(note)
        assertEquals(emptyList<String>(), deleted)
    }

    @Test
    fun removingAnotherOneDeletesTheFirst() = runTest(UnconfinedTestDispatcher()) {
        val model = model()
        model.remove(listOf(going))
        model.remove(listOf(message))
        assertEquals(listOf("going"), deleted)
        model.undoRemove()
        assertEquals(listOf("message"), keys(model.list.earlier))
    }

    @Test
    fun closingTheListEndsUndo() = runTest(UnconfinedTestDispatcher()) {
        val model = model()
        model.remove(listOf(going))
        model.leave()
        assertEquals(listOf("going"), deleted)
        assertNull(model.note)
    }

    @Test
    fun aRemovedSuggestionComesBackWithUndo() = runTest(UnconfinedTestDispatcher()) {
        val model = model()
        model.remove(model.list.suggestions)
        assertEquals(setOf(nudge.id), removedNudges.ids.value)
        model.undoRemove()
        assertEquals(emptySet<String>(), removedNudges.ids.value)
    }

    @Test
    fun anAnswerThatDidNotWorkSaysWhy() = runTest(UnconfinedTestDispatcher()) {
        val model = model()
        model.sayNo(invited)
        assertEquals(Note.Words(R.string.alert_offline_answer), model.note)
        joinResult = JoinResult.Full
        model.join(invited)
        assertEquals(Note.Words(R.string.event_full), model.note)
    }

    @Test
    fun leavingTheDrawToHelpAsksFirst() = runTest(UnconfinedTestDispatcher()) {
        val model = model()
        val asked = row("help", News.AskedToHelp(HelpResult.LeavesDraw))
        model.coOrganize(asked)
        assertEquals(AlertQuestion.LeaveDraw(asked, HelpResult.LeavesDraw), model.state.value.doing.question)
        assertEquals("nothing sent yet", emptyList<HelpResult?>(), agreements)

        // Names were drawn while they were reading.
        helpResults += HelpResult.LeavesUnseenResult
        model.coOrganize(asked, agreedTo = HelpResult.LeavesDraw)
        assertEquals(AlertQuestion.LeaveDraw(asked, HelpResult.LeavesUnseenResult), model.state.value.doing.question)

        helpResults += HelpResult.NowOrganizer
        model.coOrganize(asked, agreedTo = HelpResult.LeavesUnseenResult)
        assertNull(model.state.value.doing.question)
        assertEquals(listOf(HelpResult.LeavesDraw, HelpResult.LeavesUnseenResult), agreements)
    }

    @Test
    fun aNoToTakingOverAsksFirst() = runTest(UnconfinedTestDispatcher()) {
        val model = model()
        val asked = row("over", News.AskedToTakeOver(until = null))
        model.refuseEvent(asked)
        assertEquals(emptyList<String>(), refused)
        model.refuseEvent(asked, isSure = true)
        assertEquals(listOf("swim"), refused)
    }

    @Test
    fun leavingTheListMarksEverythingAsRead() = runTest(UnconfinedTestDispatcher()) {
        model().leave()
        assertEquals(listOf("invite", "going", "message"), read)
    }
}
