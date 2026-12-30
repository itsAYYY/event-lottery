package io.github.itsayyy.eventlottery.organizing

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.alerts.Sending
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.ownerLeft
import io.github.itsayyy.eventlottery.finding.EventRepository as FindingEvents
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TakeDownState(
    /** Null when there's no such event, or this person can't see it. */
    val event: Live<Event?> = Live.Loading,
    val me: String = "",
    val poster: Poster? = null,
    /** Everyone who gets an alert. Null as long as nobody knows, like without a connection. */
    val people: Int? = null,
    val isBusy: Boolean = false,
    val whyNot: Problem? = null,
    /** They cleared the box, but people have to know something. */
    val saysNothing: Boolean = false,
    /** How many people were told, once it's down. */
    val told: Int? = null,
) {
    private val found: Event? get() = (event as? Live.Here)?.value

    val isDown: Boolean get() = told != null || (found?.removed == true && !isBusy)

    /** If the owner deleted their profile, the last organizer can take it down. */
    val canTakeDown: Boolean get() = found?.let { me == it.ownerId || (it.ownerLeft && it.organizerIds == listOf(me)) } == true

    val canHandOver: Boolean get() = found?.ownerId == me
}

/** The most letters an alert can have. */
internal const val ALERT_LENGTH = 500

/** Takes an event down for good, with a few words for everyone who joined. */
@OptIn(ExperimentalCoroutinesApi::class)
class TakeDownViewModel(
    private val eventId: String,
    event: Flow<Live<Event?>>,
    me: Flow<String>,
    poster: Flow<Live<Poster?>>,
    private val takeDowns: TakeDownRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val doing = MutableStateFlow(TakeDownState())

    /** What the alert says. Null until they change it, because the page starts it off. */
    val typed: StateFlow<String?> = saved.getStateFlow(TYPED, null)

    private val event = tries.flatMapLatest { event }

    private val picture: Flow<Poster?> = this.event
        .map { (it as? Live.Here)?.value?.hasPoster == true }
        .distinctUntilChanged()
        .flatMapLatest { hasPoster -> if (hasPoster) poster.map { (it as? Live.Here)?.value } else flowOf(null) }

    val state: StateFlow<TakeDownState> =
        combine(this.event, me, picture, doing) { event, me, picture, doing ->
            // Once it's down, the page keeps the event it was about.
            val shown = if (doing.told != null && (event as? Live.Here)?.value == null) doing.event else event
            doing.copy(event = shown, me = me, poster = picture ?: doing.poster)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), TakeDownState())

    init {
        viewModelScope.launch {
            tries.collectLatest {
                val people = takeDowns.peopleToTell(eventId)
                doing.update { it.copy(people = people) }
            }
        }
    }

    fun type(text: String) {
        saved[TYPED] = text.take(ALERT_LENGTH)
        doing.update { it.copy(saysNothing = false, whyNot = null) }
    }

    /** [text] is what the alert says. */
    fun takeDown(text: String) {
        val now = state.value
        if (now.isBusy || now.isDown) return
        if (text.isBlank() && now.people != 0) return doing.update { it.copy(saysNothing = true) }
        doing.update { it.copy(isBusy = true, whyNot = null, event = now.event, poster = now.poster) }
        viewModelScope.launch {
            // Someone who leaves the page in the middle would otherwise take it down without telling anyone.
            val result = withContext(NonCancellable) { takeDowns.takeDown(eventId, text) }
            doing.update {
                when (result) {
                    is Sending.Failed -> it.copy(isBusy = false, whyNot = result.why)
                    is Sending.Sent -> it.copy(isBusy = false, told = result.people)
                    is Sending.OnItsWay -> it.copy(isBusy = false, told = result.people)
                    Sending.NobodyThere -> it.copy(isBusy = false, told = 0)
                }
            }
        }
    }

    fun tryAgain() {
        tries.value++
    }

    companion object {
        private const val TYPED = "typed"

        fun factory(eventId: String) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val database = app.dependencies.database
                val account = app.dependencies.account
                val found = FindingEvents(database)
                TakeDownViewModel(
                    eventId = eventId,
                    event = found.event(eventId),
                    me = account.userId,
                    poster = found.poster(eventId),
                    takeDowns = TakeDownRepository(database, account),
                    saved = createSavedStateHandle(),
                )
            }
        }
    }
}
