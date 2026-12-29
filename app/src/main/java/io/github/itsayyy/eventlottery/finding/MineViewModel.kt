package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Every draw someone joined and how it went, picked or not, with the ones joined last first. */
@OptIn(ExperimentalCoroutinesApi::class)
class MineViewModel(
    private val myEntries: Flow<Live<List<Entry>>>,
    private val eventWithId: (String) -> Flow<Live<Event?>>,
    private val minutes: Flow<Instant>,
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val currentOnlyWaiting = MutableStateFlow(false)

    val history: StateFlow<Live<List<EventDetails>>> = tries.flatMapLatest { loadHistory() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), Live.Loading)

    /** Whether the "Waiting on the draw" filter is on. */
    val onlyWaiting: StateFlow<Boolean> = currentOnlyWaiting.asStateFlow()

    /**
     * What the list shows: all of [history], or with [onlyWaiting] just the draws where no names were drawn yet,
     * even when joining has closed. If only this one is empty, they joined something, but none of it is waiting.
     */
    val shown: StateFlow<Live<List<EventDetails>>> =
        combine(history, onlyWaiting) { all, onlyWaiting ->
            if (onlyWaiting) all.map { details -> details.filter { it.standing is Standing.InDraw } } else all
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), Live.Loading)

    fun showOnlyWaiting(only: Boolean) {
        currentOnlyWaiting.value = only
    }

    fun tryAgain() {
        tries.value++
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
                MineViewModel(
                    myEntries = EntryRepository(dependencies.database, dependencies.account).myEntries(),
                    eventWithId = EventRepository(dependencies.database)::event,
                    minutes = Clock.systemUTC().minutes(),
                )
            }
        }
    }
}
