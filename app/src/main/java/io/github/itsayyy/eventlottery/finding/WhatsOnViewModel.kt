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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class ListedEvent(val event: Event, val isInDraw: Boolean)

/** The events someone can join right now, and the open ones they already joined. */
@OptIn(ExperimentalCoroutinesApi::class)
class WhatsOnViewModel(
    publicEvents: Flow<Live<List<Event>>>,
    myEntries: Flow<Live<List<Entry>>>,
    minutes: Flow<Instant>,
) : ViewModel() {
    private val tries = MutableStateFlow(1)

    val events: StateFlow<Live<List<ListedEvent>>> =
        tries.flatMapLatest { combine(publicEvents, myEntries, minutes, ::listed) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), Live.Loading)

    private fun listed(events: Live<List<Event>>, entries: Live<List<Entry>>, now: Instant): Live<List<ListedEvent>> {
        // Waiting for both means a card never shows up plain and then turns into a joined one.
        if (entries == Live.Loading) return Live.Loading
        val joined = (entries as? Live.Here)?.value.orEmpty().map { it.eventId }.toSet()
        return events.map { all ->
            all.map { ListedEvent(it, isInDraw = it.id in joined) }.filter { it.belongsAt(now) }
        }
    }

    private fun ListedEvent.belongsAt(now: Instant) = when (event.registrationAt(now)) {
        Registration.Open -> true
        Registration.Full -> isInDraw
        Registration.NotOpenYet, Registration.Closed -> false
    }

    fun tryAgain() {
        tries.value++
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val database = app.dependencies.database
                WhatsOnViewModel(
                    EventRepository(database).publicEvents(),
                    EntryRepository(database, app.dependencies.account).myEntries(),
                    Clock.systemUTC().minutes(),
                )
            }
        }
    }
}

/** Long enough to turn the phone without loading everything again. */
internal const val KEEP_READY_MILLISECONDS = 5_000L
