package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/**
 * Search looks further than the events list: full events and ones that aren't open yet can be found too.
 * With an empty search box, the filters narrow down all of them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(
    publicEvents: Flow<Live<List<Event>>>,
    myEntries: Flow<Live<List<Entry>>>,
    minutes: Flow<Instant>,
    signIn: Flow<SignIn>,
    private val signInAgain: () -> Unit,
    zone: ZoneId,
    poster: (eventId: String) -> Flow<Live<Poster?>>,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val posters = CardPosters(poster, viewModelScope)

    private val tries = MutableStateFlow(1)

    /** What's in the search box. */
    val typed: StateFlow<String> = saved.getStateFlow(TYPED, "")

    val filters: StateFlow<Filters> = saved.getStateFlow(FILTERS, Filters())

    private val notClosed = tries.flatMapLatest {
        signIn.whenSignedIn { me ->
            combine(publicEvents, myEntries, minutes) { events, entries, now ->
                listed(events, entries, now, me).map { all -> all.filter { it.event.registrationAt(now) != Registration.Closed } }
            }
        }
    }.withoutLoadingAgain()

    val results: StateFlow<Live<List<ListedEvent>>> =
        combine(notClosed, typed, filters) { events, text, filters -> events.map { it.fitting(filters, zone).matching(text) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), Live.Loading)

    fun type(text: String) {
        saved[TYPED] = text
    }

    fun filterBy(filters: Filters) {
        saved[FILTERS] = filters
    }

    fun clear() {
        type("")
        filterBy(Filters())
    }

    fun tryAgain() {
        signInAgain()
        tries.value++
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                val events = EventRepository(dependencies.database)
                SearchViewModel(
                    publicEvents = events.publicEvents(),
                    myEntries = EntryRepository(dependencies.database, dependencies.account).myEntries(),
                    minutes = Clock.systemUTC().minutes(),
                    signIn = dependencies.account.state,
                    signInAgain = dependencies.account::signIn,
                    zone = ZoneId.systemDefault(),
                    poster = events::poster,
                    saved = createSavedStateHandle(),
                )
            }
        }

        private const val TYPED = "typed"
        private const val FILTERS = "filters"
    }
}
