package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** Search looks further than the events list: full events and ones that aren't open yet can be found too. */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(
    publicEvents: Flow<Live<List<Event>>>,
    myEntries: Flow<Live<List<Entry>>>,
    minutes: Flow<Instant>,
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val currentText = MutableStateFlow("")

    /** What's in the search box. */
    val typed: StateFlow<String> = currentText.asStateFlow()

    private val notClosed = tries.flatMapLatest {
        combine(publicEvents, myEntries, minutes) { events, entries, now ->
            listed(events, entries).map { all -> all.filter { it.event.registrationAt(now) != Registration.Closed } }
        }
    }

    val results: StateFlow<Live<List<ListedEvent>>> =
        combine(notClosed, typed) { events, text -> events.map { it.matching(text) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), Live.Loading)

    fun type(text: String) {
        currentText.value = text
    }

    fun tryAgain() {
        tries.value++
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                SearchViewModel(
                    EventRepository(dependencies.database).publicEvents(),
                    EntryRepository(dependencies.database, dependencies.account).myEntries(),
                    Clock.systemUTC().minutes(),
                )
            }
        }
    }
}
