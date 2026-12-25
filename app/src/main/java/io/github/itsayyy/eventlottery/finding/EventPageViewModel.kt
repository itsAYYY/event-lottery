package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.firestore.GeoPoint
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EventPageState(
    /** Null inside [Live.Here] when no event has this ID, like with an old QR code. */
    val details: Live<EventDetails?> = Live.Loading,
    val action: Action = Action.None,
)

data class EventDetails(val event: Event, val standing: Standing)

/** What happens after someone taps Join or Leave. When it works, [EventDetails.standing] changes instead. */
sealed interface Action {
    data object None : Action

    data object Working : Action

    data class CouldNotJoin(val why: JoinResult) : Action

    data class CouldNotLeave(val why: LeaveResult) : Action
}

@OptIn(ExperimentalCoroutinesApi::class)
class EventPageViewModel(
    event: Flow<Live<Event?>>,
    myEntry: Flow<Live<Entry?>>,
    userId: Flow<String>,
    minutes: Flow<Instant>,
    private val joinDraw: suspend (GeoPoint?) -> JoinResult,
    private val leaveDraw: suspend () -> LeaveResult,
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val action = MutableStateFlow<Action>(Action.None)

    private val details = tries.flatMapLatest { combine(event, myEntry, userId, minutes, ::detailsOf) }

    val state: StateFlow<EventPageState> = combine(details, action, ::EventPageState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), EventPageState())

    private fun detailsOf(event: Live<Event?>, entry: Live<Entry?>, userId: String, now: Instant): Live<EventDetails?> {
        // Without this, someone who is in the draw would see "Join" for a moment.
        if (entry == Live.Loading) return Live.Loading
        val myEntry = (entry as? Live.Here)?.value
        return event.map { it?.let { found -> EventDetails(found, found.standingOf(userId, myEntry, now)) } }
    }

    /** [location] is needed when the event asks for one. */
    fun join(location: GeoPoint? = null) = act {
        when (val result = joinDraw(location)) {
            JoinResult.Joined, JoinResult.AlreadyIn -> Action.None
            else -> Action.CouldNotJoin(result)
        }
    }

    fun leave() = act {
        when (val result = leaveDraw()) {
            LeaveResult.Left -> Action.None
            else -> Action.CouldNotLeave(result)
        }
    }

    private fun act(change: suspend () -> Action) {
        // A second tap while the first is still going would be a second join.
        if (action.value == Action.Working) return
        action.value = Action.Working
        viewModelScope.launch { action.value = change() }
    }

    /** The person has read why it didn't work. */
    fun dismissProblem() {
        if (action.value != Action.Working) action.value = Action.None
    }

    fun tryAgain() {
        tries.value++
    }

    companion object {
        fun factory(eventId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                val entries = EntryRepository(dependencies.database, dependencies.account)
                EventPageViewModel(
                    event = EventRepository(dependencies.database).event(eventId),
                    myEntry = entries.myEntry(eventId),
                    userId = dependencies.account.userId,
                    minutes = Clock.systemUTC().minutes(),
                    joinDraw = { location -> entries.join(eventId, location) },
                    leaveDraw = { entries.leave(eventId) },
                )
            }
        }
    }
}
