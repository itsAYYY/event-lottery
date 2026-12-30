package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.firestore.GeoPoint
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.alerts.MyInviteRepository
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.draw.AnswerRepository
import io.github.itsayyy.eventlottery.draw.AnswerResult
import io.github.itsayyy.eventlottery.organizing.CommentRepository
import io.github.itsayyy.eventlottery.profile.Account
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EventPageState(
    /** Null inside [Live.Here] when no event has this ID, like with an old QR code. */
    val details: Live<EventDetails?> = Live.Loading,
    val action: Action = Action.None,
    /** Null for someone who only uses the phone's own account. Some events ask for more than that. */
    val account: Account? = null,
    /** Apart from the event, so comments that won't load don't get in its way. */
    val comments: Live<List<Comment>> = Live.Loading,
)

data class EventDetails(val event: Event, val standing: Standing, val poster: Poster? = null)

/** What happens after someone taps a button. When it works, [EventDetails.standing] changes instead. */
sealed interface Action {
    data object None : Action

    data object Working : Action

    /** Waiting for the phone to say where it is. */
    data object FindingPhone : Action

    data object CouldNotFindPhone : Action

    data class CouldNotJoin(val why: JoinResult) : Action

    data class CouldNotLeave(val why: LeaveResult) : Action

    data class CouldNotAnswer(val why: AnswerResult) : Action
}

val Action.isBusy: Boolean get() = this == Action.Working || this == Action.FindingPhone

/** What the page can change. Every one of these needs a connection. */
class EventPageChanges(
    val join: suspend (GeoPoint?) -> JoinResult,
    val leave: suspend () -> LeaveResult,
    val accept: suspend () -> AnswerResult,
    val decline: suspend () -> AnswerResult,
    val undoDecline: suspend () -> AnswerResult,
    /** Null when the phone can't tell where it is. */
    val findPhone: suspend () -> GeoPoint?,
    val sendConfirmation: suspend () -> Unit,
)

@OptIn(ExperimentalCoroutinesApi::class)
class EventPageViewModel(
    private val event: Flow<Live<Event?>>,
    private val myEntry: Flow<Live<Entry?>>,
    private val poster: Flow<Live<Poster?>>,
    comments: Flow<Live<List<Comment>>>,
    private val signedIn: Flow<SignIn.Done>,
    private val minutes: Flow<Instant>,
    private val changes: EventPageChanges,
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val action = MutableStateFlow<Action>(Action.None)

    private val details = tries.flatMapLatest { followEvent() }

    val state: StateFlow<EventPageState> =
        combine(details, action, signedIn, tries.flatMapLatest { comments }) { details, action, me, comments ->
            EventPageState(details, action, me.account, comments)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), EventPageState())

    /** The event answers two questions, what's in it and whether it has a poster, but it's only followed once. */
    private fun followEvent(): Flow<Live<EventDetails?>> = channelFlow {
        val event = event.stateIn(this)
        val posterIfAny = event
            .map { (it as? Live.Here)?.value?.hasPoster == true }
            .distinctUntilChanged()
            .flatMapLatest { hasPoster -> if (hasPoster) poster else flowOf(Live.Here(null)) }
        combine(event, myEntry, posterIfAny, signedIn, minutes, ::detailsOf).collect { send(it) }
    }

    private fun detailsOf(
        event: Live<Event?>,
        entry: Live<Entry?>,
        poster: Live<Poster?>,
        me: SignIn.Done,
        now: Instant,
    ): Live<EventDetails?> {
        // Without this, someone who is in the draw would see "Join" for a moment, or a card that changes shape.
        if (entry == Live.Loading || poster == Live.Loading) return Live.Loading
        val myEntry = (entry as? Live.Here)?.value
        return event.map {
            it?.let { found ->
                EventDetails(found, found.standingOf(me.userId, myEntry, now), (poster as? Live.Here)?.value)
            }
        }
    }

    fun join() = act { joinFrom(place = null) }

    /** For events that ask for a location. The phone has to be allowed to say where it is. */
    fun joinWithLocation() = act(Action.FindingPhone) {
        when (val place = changes.findPhone()) {
            null -> Action.CouldNotFindPhone
            else -> joinFrom(place)
        }
    }

    private suspend fun joinFrom(place: GeoPoint?): Action = when (val result = changes.join(place)) {
        JoinResult.Joined, JoinResult.AlreadyIn -> Action.None
        else -> Action.CouldNotJoin(result)
    }

    fun leave() = act {
        when (val result = changes.leave()) {
            LeaveResult.Left -> Action.None
            else -> Action.CouldNotLeave(result)
        }
    }

    fun accept() = answer(changes.accept)

    fun decline() = answer(changes.decline)

    fun undoDecline() = answer(changes.undoDecline)

    private fun answer(change: suspend () -> AnswerResult) = act {
        when (val result = change()) {
            AnswerResult.Saved -> Action.None
            else -> Action.CouldNotAnswer(result)
        }
    }

    private fun act(meanwhile: Action = Action.Working, change: suspend () -> Action) {
        // A second tap while the first is still going would do the same thing twice.
        if (action.value.isBusy) return
        action.value = meanwhile
        viewModelScope.launch { action.value = change() }
    }

    fun sendConfirmation() {
        viewModelScope.launch { changes.sendConfirmation() }
    }

    /** The person has read why it didn't work. */
    fun dismissProblem() {
        if (!action.value.isBusy) action.value = Action.None
    }

    fun tryAgain() {
        tries.value++
    }

    companion object {
        fun factory(eventId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val account = app.dependencies.account
                val events = EventRepository(app.dependencies.database)
                val entries = EntryRepository(app.dependencies.database, account)
                val invites = MyInviteRepository(app.dependencies.database, account)
                val answers = AnswerRepository(app.dependencies.database, account)
                val phone = PhoneLocation(app)
                EventPageViewModel(
                    event = events.event(eventId),
                    myEntry = entries.myEntry(eventId),
                    poster = events.poster(eventId),
                    comments = CommentRepository(app.dependencies.database, account).commentsOn(eventId),
                    signedIn = account.state.filterIsInstance(),
                    minutes = Clock.systemUTC().minutes(),
                    changes = EventPageChanges(
                        join = { place -> joinFromPage(eventId, place, entries, invites) },
                        leave = { entries.leave(eventId) },
                        accept = { answers.accept(eventId) },
                        decline = { answers.decline(eventId) },
                        undoDecline = { answers.undo(eventId) },
                        findPhone = phone::find,
                        sendConfirmation = { account.sendConfirmation() },
                    ),
                )
            }
        }
    }
}
