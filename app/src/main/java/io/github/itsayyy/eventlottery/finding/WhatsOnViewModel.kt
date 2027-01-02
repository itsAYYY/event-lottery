package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.firestore.GeoPoint
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.KeptDraft
import io.github.itsayyy.eventlottery.profile.Account
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WhatsOnState(
    val events: Live<List<ListedEvent>> = Live.Loading,
    val action: Action = Action.None,
    /** The event that [action] is about. */
    val actingOn: String? = null,
    /** Null for someone who only uses the phone's own account. Some events ask for more than that. */
    val account: Account? = null,
    /** Whether they started making an event and left halfway. */
    val hasUnfinishedEvent: Boolean = false,
)

/** What someone can change from the list. Joining and leaving need a connection. */
class WhatsOnChanges(
    val join: suspend (eventId: String, GeoPoint?) -> JoinResult,
    val leave: suspend (eventId: String) -> LeaveResult,
    /** Null when the phone can't tell where it is. */
    val findPhone: suspend () -> GeoPoint?,
    val sendConfirmation: suspend () -> Unit,
    /** Asks for the phone's ID again, after the first time failed. */
    val signInAgain: () -> Unit,
)

/** The events someone can join right now, and the open ones they already joined. */
@OptIn(ExperimentalCoroutinesApi::class)
class WhatsOnViewModel(
    publicEvents: Flow<Live<List<Event>>>,
    myEntries: Flow<Live<List<Entry>>>,
    minutes: Flow<Instant>,
    private val signIn: Flow<SignIn>,
    private val drafts: DraftStore,
    private val changes: WhatsOnChanges,
    poster: (eventId: String) -> Flow<Live<Poster?>>,
) : ViewModel() {
    val posters = CardPosters(poster, viewModelScope)

    private val tries = MutableStateFlow(1)
    private val actions = DrawActions(viewModelScope, changes.findPhone)
    private val actingOn = MutableStateFlow<String?>(null)
    private val unfinished = MutableStateFlow<Unfinished?>(null)
    private var thrownAway: Unfinished? = null

    private class Unfinished(val owner: String, val draft: KeptDraft)

    private val events = tries.flatMapLatest {
        signIn.whenSignedIn { me ->
            combine(publicEvents, myEntries, minutes) { events, entries, now ->
                listed(events, entries, now, me).map { all -> all.filter { it.belongsAt(now) } }
            }
        }
    }.withoutLoadingAgain()

    val state: StateFlow<WhatsOnState> =
        combine(events, actions.action, actingOn, signIn, unfinished) { events, action, actingOn, signIn, unfinished ->
            val me = signIn as? SignIn.Done
            val isMine = unfinished != null && unfinished.owner == me?.userId
            WhatsOnState(events, action, actingOn, me?.account, hasUnfinishedEvent = isMine)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), WhatsOnState())

    private fun ListedEvent.belongsAt(now: Instant) = when (event.registrationAt(now)) {
        Registration.Open -> true
        Registration.Full -> isInDraw
        Registration.NotOpenYet, Registration.Closed -> false
    }

    fun join(eventId: String) = actOn(eventId) { actions.join { changes.join(eventId, it) } }

    /** For events that ask for a location. The phone has to be allowed to say where it is. */
    fun joinWithLocation(eventId: String) = actOn(eventId) { actions.joinWithLocation { changes.join(eventId, it) } }

    fun leave(eventId: String) = actOn(eventId) { actions.leave { changes.leave(eventId) } }

    private fun actOn(eventId: String, start: () -> Unit) {
        if (actions.action.value.isBusy) return
        actingOn.value = eventId
        start()
    }

    /** The person has read why it didn't work. */
    fun dismissProblem() = actions.dismissProblem()

    fun sendConfirmation() {
        viewModelScope.launch { changes.sendConfirmation() }
    }

    /** Call this whenever the list comes back into view, because the draft changes on another screen. */
    fun lookForUnfinishedEvent() {
        viewModelScope.launch {
            val me = signIn.filterIsInstance<SignIn.Done>().first().userId
            unfinished.value = drafts.read(me)?.let { Unfinished(me, it) }
        }
    }

    fun throwUnfinishedEventAway() {
        val thrown = unfinished.value ?: return
        thrownAway = thrown
        unfinished.value = null
        viewModelScope.launch { drafts.forget(thrown.owner) }
    }

    /** Works until they throw another one away or leave the list. */
    fun bringUnfinishedEventBack() {
        val thrown = thrownAway ?: return
        thrownAway = null
        unfinished.value = thrown
        viewModelScope.launch { drafts.keep(thrown.owner, thrown.draft) }
    }

    fun tryAgain() {
        changes.signInAgain()
        tries.value++
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val database = app.dependencies.database
                val account = app.dependencies.account
                val events = EventRepository(database)
                val entries = EntryRepository(database, account)
                val phone = PhoneLocation(app)
                WhatsOnViewModel(
                    publicEvents = events.publicEvents(),
                    myEntries = entries.myEntries(),
                    minutes = Clock.systemUTC().minutes(),
                    signIn = account.state,
                    drafts = DraftStore(app.filesDir),
                    changes = WhatsOnChanges(
                        join = entries::join,
                        leave = entries::leave,
                        findPhone = phone::find,
                        sendConfirmation = { account.sendConfirmation() },
                        signInAgain = account::signIn,
                    ),
                    poster = events::poster,
                )
            }
        }
    }
}

/** Long enough to turn the phone without loading everything again. */
internal const val KEEP_READY_MILLISECONDS = 5_000L
