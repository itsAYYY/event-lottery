package io.github.itsayyy.eventlottery.alerts

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.firestore.GeoPoint
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Action
import io.github.itsayyy.eventlottery.finding.DrawActions
import io.github.itsayyy.eventlottery.finding.EventRepository
import io.github.itsayyy.eventlottery.finding.JoinResult
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PhoneLocation
import io.github.itsayyy.eventlottery.finding.map
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.HandoverAnswer
import io.github.itsayyy.eventlottery.organizing.HandoverRepository
import io.github.itsayyy.eventlottery.profile.Account
import io.github.itsayyy.eventlottery.profile.ProfileRepository
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlertsState(
    val list: Live<AlertsList> = Live.Loading,
    val doing: Doing = Doing(),
    /** Null for someone who only uses the phone's own account. Some events ask for more than that. */
    val account: Account? = null,
    /** Null until it's known, or when they have no profile yet. That's where the switch for alerts is saved. */
    val profile: Profile? = null,
)

/** The three parts of the list. */
data class AlertsList(val waiting: List<AlertRow>, val suggestions: List<AlertRow>, val earlier: List<AlertRow>) {
    val isEmpty: Boolean get() = waiting.isEmpty() && suggestions.isEmpty() && earlier.isEmpty()
}

/** What's going on because of a tap. */
data class Doing(
    val action: Action = Action.None,
    /** The key of the row it's about. */
    val row: String? = null,
    val question: AlertQuestion? = null,
    val note: Note? = null,
)

/** Something that can't be undone, so it asks first. */
sealed interface AlertQuestion {
    val row: AlertRow

    /** [loss] is what they give up by becoming a co-organizer. */
    data class LeaveDraw(override val row: AlertRow, val loss: HelpResult) : AlertQuestion
    data class RefuseEvent(override val row: AlertRow) : AlertQuestion
}

/** A few words at the bottom that go away by themselves. */
sealed interface Note {
    /** With Undo. */
    data class Removed(val several: Boolean) : Note
    data class Words(@StringRes val text: Int) : Note
}

/** What the screen can change. */
class AlertChanges(
    val join: suspend (eventId: String, place: GeoPoint?) -> JoinResult,
    val decline: suspend (eventId: String) -> DeclineResult,
    val takeBackNo: suspend (eventId: String) -> TakeBackResult,
    val helpOrganize: suspend (eventId: String, agreedTo: HelpResult?) -> HelpResult,
    val takeOver: suspend (eventId: String) -> HandoverAnswer,
    val refuseEvent: suspend (eventId: String) -> HandoverAnswer,
    val markAsRead: suspend (List<Alert>) -> Unit,
    val remove: suspend (List<Alert>) -> Unit,
    val removedNudges: RemovedNudges,
    val setWantsNotifications: suspend (Boolean) -> Unit,
    val findPhone: suspend () -> GeoPoint?,
    val sendConfirmation: suspend () -> Unit,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AlertsViewModel(
    news: Flow<Live<List<AlertRow>>>,
    nudges: Flow<List<Nudge>>,
    profile: Flow<Live<Profile?>>,
    signedIn: Flow<SignIn.Done>,
    private val posterOf: (eventId: String) -> Flow<Live<Poster?>>,
    private val changes: AlertChanges,
    /** For small changes that still have to happen when someone closes the screen right after a tap. */
    private val lasting: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val actions = DrawActions(viewModelScope, changes.findPhone)
    private val doing = MutableStateFlow(Doing())

    /** Rows that were answered just now. They stay where they are, so nothing jumps away under a finger. */
    private val answered = MutableStateFlow(emptySet<String>())

    /** The alerts that were removed. They're only deleted when Undo is gone. */
    private val hidden = MutableStateFlow(emptySet<String>())
    private var undoable = emptyList<AlertRow>()
    private var noteTimer: Job? = null

    private val list = tries.flatMapLatest {
        combine(news, nudges, answered, hidden) { news, nudges, answered, hidden ->
            news.map { all -> listOf(all.filterNot { row -> row.alerts.all { it.id in hidden } }, nudges, answered) }
        }
    }

    val state: StateFlow<AlertsState> =
        combine(list, doing, actions.action, signedIn, profile) { list, doing, action, me, profile ->
            AlertsState(list, doing.copy(action = action), me.account, (profile as? Live.Here)?.value)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), AlertsState())

    private fun listOf(rows: List<AlertRow>, nudges: List<Nudge>, answered: Set<String>): AlertsList {
        val (waiting, earlier) = rows.partition { it.news.needsAnswer || it.key in answered }
        return AlertsList(waiting, nudges.map { it.asRow(zone) }, earlier)
    }

    fun poster(eventId: String): Flow<Live<Poster?>> = posterOf(eventId)

    fun tryAgain() {
        tries.value++
    }

    /** Someone opens the list. What they answered last time has moved down by now. */
    fun arrive() {
        answered.value = emptySet()
    }

    /** They've seen everything in the list, so the next time only newer alerts stand out. */
    fun leave() {
        val list = (state.value.list as? Live.Here)?.value ?: return
        markAsRead((list.waiting + list.earlier).filter { it.isNew })
    }

    fun open(row: AlertRow) = markAsRead(listOf(row).filter { it.isNew })

    private fun markAsRead(rows: List<AlertRow>) {
        val alerts = rows.flatMap { it.alerts }
        if (alerts.isNotEmpty()) lasting.launch { changes.markAsRead(alerts) }
    }

    fun join(row: AlertRow) {
        startOn(row)
        actions.join { place -> joinFrom(row, place) }
    }

    /** For events that ask for a location. The phone has to be allowed to say where it is. */
    fun joinWithLocation(row: AlertRow) {
        startOn(row)
        actions.joinWithLocation { place -> joinFrom(row, place) }
    }

    private suspend fun joinFrom(row: AlertRow, place: GeoPoint?) =
        changes.join(row.eventId, place).also { it.problem?.let(::tell) }

    fun sayNo(row: AlertRow) = answer(row) { changes.decline(row.eventId).problem }

    fun undoNo(row: AlertRow) = answer(row) { changes.takeBackNo(row.eventId).problem }

    /** Asks first when it takes them out of the draw. [agreedTo] is what they read before saying yes. */
    fun coOrganize(row: AlertRow, agreedTo: HelpResult? = null) {
        val loss = (row.news as? News.AskedToHelp)?.loss
        if (loss != null && agreedTo == null) return ask(AlertQuestion.LeaveDraw(row, loss))
        answer(row) {
            when (val result = changes.helpOrganize(row.eventId, agreedTo)) {
                // Something changed while they were reading, so it asks again.
                HelpResult.LeavesDraw, HelpResult.GivesUpSpot, HelpResult.LeavesUnseenResult -> {
                    ask(AlertQuestion.LeaveDraw(row, result))
                    null
                }
                else -> result.problem
            }
        }
    }

    fun takeOver(row: AlertRow) = answer(row) { changes.takeOver(row.eventId).problem }

    fun refuseEvent(row: AlertRow, isSure: Boolean = false) {
        if (!isSure) return ask(AlertQuestion.RefuseEvent(row))
        answer(row) { changes.refuseEvent(row.eventId).problem }
    }

    /** [change] gives back what went wrong, or null. */
    private fun answer(row: AlertRow, change: suspend () -> Int?) {
        startOn(row)
        actions.act {
            change()?.let(::tell)
            Action.None
        }
    }

    private fun startOn(row: AlertRow) {
        answered.update { it + row.key }
        doing.update { it.copy(row = row.key, question = null) }
    }

    private fun ask(question: AlertQuestion) = doing.update { it.copy(question = question) }

    fun closeQuestion() = doing.update { it.copy(question = null) }

    /** A question about joining is open now, and it says what went wrong. */
    fun dismissProblem() = actions.dismissProblem()

    /** Suggestions stay away on this phone. Alerts are deleted everywhere, but not before Undo is gone. */
    fun remove(rows: List<AlertRow>) {
        show(Note.Removed(several = rows.size > 1))
        undoable = rows
        hidden.update { it + rows.alertIds }
        changes.removedNudges.add(rows.nudges)
    }

    fun undoRemove() {
        hidden.update { it - undoable.alertIds.toSet() }
        changes.removedNudges.takeOut(undoable.nudges)
        undoable = emptyList()
        closeNote()
    }

    private val List<AlertRow>.alertIds get() = flatMap { row -> row.alerts.map(Alert::id) }
    private val List<AlertRow>.nudges get() = mapNotNull { (it.news as? News.Suggestion)?.nudge }

    fun tell(@StringRes words: Int) = show(Note.Words(words))

    private fun show(note: Note) {
        deleteForGood()
        doing.update { it.copy(note = note) }
        noteTimer?.cancel()
        noteTimer = viewModelScope.launch {
            delay(NOTE_TIME)
            deleteForGood()
            doing.update { it.copy(note = null) }
        }
    }

    private fun closeNote() {
        noteTimer?.cancel()
        doing.update { it.copy(note = null) }
    }

    /** Undo is gone, or about to be. */
    private fun deleteForGood() {
        val alerts = undoable.flatMap { it.alerts }
        undoable = emptyList()
        if (alerts.isNotEmpty()) lasting.launch { changes.remove(alerts) }
    }

    override fun onCleared() = deleteForGood()

    fun setWantsNotifications(wants: Boolean) {
        lasting.launch { changes.setWantsNotifications(wants) }
    }

    fun sendConfirmation() {
        viewModelScope.launch { changes.sendConfirmation() }
    }

    companion object {
        val NOTE_TIME = 6.seconds

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val (database, account) = app.dependencies.run { database to account }
                val alerts = AlertRepository(database, account)
                val invites = MyInviteRepository(database, account)
                val handovers = HandoverRepository(database, account)
                val removedNudges = RemovedNudges(app)
                AlertsViewModel(
                    news = MyNews(database, account).rows(),
                    nudges = NudgeRepository(database, account, removedNudges).nudges(),
                    profile = ProfileRepository(database, account, DraftStore(app.filesDir)).myProfile(),
                    signedIn = account.state.filterIsInstance(),
                    posterOf = EventRepository(database)::poster,
                    changes = AlertChanges(
                        join = invites::join,
                        decline = invites::decline,
                        takeBackNo = invites::takeBackNo,
                        helpOrganize = invites::helpOrganize,
                        takeOver = handovers::accept,
                        refuseEvent = handovers::sayNo,
                        markAsRead = alerts::markAsRead,
                        remove = alerts::remove,
                        removedNudges = removedNudges,
                        setWantsNotifications = alerts::setWantsNotifications,
                        findPhone = PhoneLocation(app)::find,
                        sendConfirmation = { account.sendConfirmation() },
                    ),
                )
            }
        }
    }
}

/** A nudge as a row of its own. It doesn't stand out as new, because it's only a suggestion. */
internal fun Nudge.asRow(zone: ZoneId) = AlertRow(
    key = id,
    news = News.Suggestion(this),
    eventId = event.id,
    eventName = event.name,
    event = event,
    foil = null,
    at = since(zone),
    isNew = false,
)

private fun Nudge.since(zone: ZoneId): Instant = when (this) {
    is Nudge.DrawNames -> event.registrationClosesAt.toInstant()
    is Nudge.Tomorrow -> date.minusDays(1).atStartOfDay(zone).toInstant()
    is Nudge.NotAnswered -> deadline - Duration.ofDays(1)
}

// What to say when an answer didn't work. Null when it did, or when a question says it.

private val JoinResult.problem: Int?
    get() = when (this) {
        JoinResult.Joined, JoinResult.AlreadyIn -> null
        JoinResult.NeedsProfile, JoinResult.NeedsLocation, JoinResult.NeedsVerifiedAccount -> null
        JoinResult.Full -> R.string.event_full
        JoinResult.Closed -> R.string.event_closed
        JoinResult.NotOpenYet -> R.string.alert_not_open
        JoinResult.NeedsInvite, JoinResult.NoEvent, JoinResult.OwnEvent -> R.string.alert_invite_over
        JoinResult.NoConnection -> R.string.alert_offline_answer
        JoinResult.NotAllowed, JoinResult.SomethingElse -> R.string.problem_else
    }

private val DeclineResult.problem: Int?
    get() = when (this) {
        DeclineResult.Declined -> null
        DeclineResult.NoInvite -> R.string.alert_invite_over
        DeclineResult.NoConnection -> R.string.alert_offline_answer
        DeclineResult.SomethingElse -> R.string.problem_else
    }

private val TakeBackResult.problem: Int?
    get() = when (this) {
        TakeBackResult.OpenAgain -> null
        TakeBackResult.NoInvite -> R.string.alert_invite_over
        TakeBackResult.NoConnection -> R.string.alert_offline_answer
        TakeBackResult.SomethingElse -> R.string.problem_else
    }

private val HelpResult.problem: Int?
    get() = when (this) {
        HelpResult.NowOrganizer, HelpResult.LeavesDraw, HelpResult.GivesUpSpot, HelpResult.LeavesUnseenResult -> null
        HelpResult.NoInvite, HelpResult.NoEvent -> R.string.alert_invite_over
        HelpResult.TooManyOrganizers -> R.string.alert_too_many_organizers
        HelpResult.NoConnection -> R.string.alert_offline_answer
        HelpResult.SomethingElse -> R.string.problem_else
    }

private val HandoverAnswer.problem: Int?
    get() = when (this) {
        HandoverAnswer.NowOwner, HandoverAnswer.SaidNo -> null
        HandoverAnswer.TooLate -> R.string.problem_too_late
        HandoverAnswer.NoProfile -> R.string.alert_needs_profile
        HandoverAnswer.NoConnection -> R.string.alert_offline_answer
        HandoverAnswer.SomethingElse -> R.string.problem_else
    }
