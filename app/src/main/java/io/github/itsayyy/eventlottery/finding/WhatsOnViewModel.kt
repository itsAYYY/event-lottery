package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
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

/** The events someone can join right now. */
@OptIn(ExperimentalCoroutinesApi::class)
class WhatsOnViewModel(publicEvents: Flow<Live<List<Event>>>, minutes: Flow<Instant>) : ViewModel() {
    private val tries = MutableStateFlow(1)

    val events: StateFlow<Live<List<Event>>> =
        combine(tries.flatMapLatest { publicEvents }, minutes) { events, now ->
            events.map { all -> all.filter { it.registrationAt(now) == Registration.Open } }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), Live.Loading)

    fun tryAgain() {
        tries.value++
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                WhatsOnViewModel(EventRepository(app.dependencies.database).publicEvents(), Clock.systemUTC().minutes())
            }
        }
    }
}

/** Long enough to turn the phone without loading everything again. */
internal const val KEEP_READY_MILLISECONDS = 5_000L
