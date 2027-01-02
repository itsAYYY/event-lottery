package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class MineState(
    val cards: Live<MyCards> = Live.Loading,
    /** Whether the "Waiting on the draw" filter is on. */
    val onlyWaiting: Boolean = false,
)

/** Every draw someone joined and how it went, picked or not, and every event they run. */
@OptIn(ExperimentalCoroutinesApi::class)
class MineViewModel(
    private val myEntries: Flow<Live<List<Entry>>>,
    private val eventWithId: (String) -> Flow<Live<Event?>>,
    eventsRunBy: (userId: String) -> Flow<Live<List<Event>>>,
    private val minutes: Flow<Instant>,
    signIn: Flow<SignIn>,
    /** Asks for the phone's ID again, after the first time failed. */
    private val signInAgain: () -> Unit,
    poster: (eventId: String) -> Flow<Live<Poster?>>,
) : ViewModel() {
    val posters = CardPosters(poster, viewModelScope)

    private val tries = MutableStateFlow(1)
    private val onlyWaiting = MutableStateFlow(false)

    private val cards = tries.flatMapLatest {
        signIn.whenSignedIn { me ->
            combine(loadHistory(), eventsRunBy(me), minutes) { joined, running, now -> together(joined, running, me, now) }
        }
    }.withoutLoadingAgain()

    val state: StateFlow<MineState> = combine(cards, onlyWaiting, ::MineState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), MineState())

    fun showOnlyWaiting(only: Boolean) {
        onlyWaiting.value = only
    }

    fun tryAgain() {
        signInAgain()
        tries.value++
    }

    private fun together(joined: Live<List<EventDetails>>, running: Live<List<Event>>, me: String, now: Instant): Live<MyCards> {
        val both = listOf(joined, running)
        if (Live.Loading in both) return Live.Loading
        // Without a connection the phone can still have saved one of the two, and that's worth showing.
        val failures = both.filterIsInstance<Live.Failed>()
        failures.firstOrNull { it.why != Problem.NoConnection || failures.size == both.size }?.let { return it }

        val theirs = (running as? Live.Here)?.value.orEmpty().map { EventDetails(it, it.standingOf(me, null, now)) }
        return Live.Here(
            cardsOf((joined as? Live.Here)?.value.orEmpty(), theirs, now),
            isOld = failures.isNotEmpty() || both.any { it is Live.Here && it.isOld },
        )
    }

    private fun loadHistory(): Flow<Live<List<EventDetails>>> {
        // Only a new or deleted entry changes which events to follow. One that was picked doesn't.
        val events = myEntries
            .map { entries -> (entries as? Live.Here)?.value.orEmpty().map { it.eventId } }
            .distinctUntilChanged()
            .flatMapLatest(::eventsWithIds)
        return combine(myEntries, events, minutes, ::historyOf)
    }

    private fun eventsWithIds(ids: List<String>): Flow<Map<String, Live<Event?>>> =
        if (ids.isEmpty()) flowOf(emptyMap()) else combine(ids.map(eventWithId)) { ids.zip(it).toMap() }

    private fun historyOf(
        entries: Live<List<Entry>>,
        events: Map<String, Live<Event?>>,
        now: Instant,
    ): Live<List<EventDetails>> {
        if (entries !is Live.Here) return entries.map { emptyList() }
        val found = entries.value.map { events[it.eventId] ?: Live.Loading }
        if (Live.Loading in found) return Live.Loading
        // One event that won't load shouldn't hide the others. When none of them load, that's the news.
        if (found.isNotEmpty() && found.all { it is Live.Failed }) return found.first().map { emptyList() }

        val details = entries.value.zip(found).mapNotNull { (entry, live) ->
            (live as? Live.Here)?.value?.let { event -> EventDetails(event, event.standingOf(entry.userId, entry, now)) }
        }
        return Live.Here(details, isOld = entries.isOld || found.any { it is Live.Here && it.isOld })
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                val events = EventRepository(dependencies.database)
                MineViewModel(
                    myEntries = EntryRepository(dependencies.database, dependencies.account).myEntries(),
                    eventWithId = events::event,
                    eventsRunBy = events::eventsRunBy,
                    minutes = Clock.systemUTC().minutes(),
                    signIn = dependencies.account.state,
                    signInAgain = dependencies.account::signIn,
                    poster = events::poster,
                )
            }
        }
    }
}
