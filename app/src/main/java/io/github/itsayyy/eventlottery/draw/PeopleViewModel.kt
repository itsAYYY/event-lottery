package io.github.itsayyy.eventlottery.draw

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.EventRepository
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.whenSignedIn
import io.github.itsayyy.eventlottery.profile.SignIn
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

/** Taking back the spot of [entry]. [result] is null while it's going on. */
data class TakingBack(val entry: Entry, val result: CancelResult? = null)

data class PeopleState(val everything: Live<EventWithPeople?> = Live.Loading, val takingBack: TakingBack? = null)

/** An event's four lists of people, for its organizers. */
@OptIn(ExperimentalCoroutinesApi::class)
class PeopleViewModel(
    event: Flow<Live<Event?>>,
    people: Flow<Live<EventPeople>>,
    signIn: Flow<SignIn>,
    minutes: Flow<Instant>,
    private val cancel: suspend (userId: String) -> CancelResult,
    /** Asks for the phone's ID again, after the first time failed. */
    private val signInAgain: () -> Unit,
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val takingBack = MutableStateFlow<TakingBack?>(null)

    private val everything = tries.flatMapLatest {
        signIn.whenSignedIn { _ -> combine(event, people, minutes, ::together) }
    }

    val state: StateFlow<PeopleState> = combine(everything, takingBack, ::PeopleState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), PeopleState())

    fun takeBack(entry: Entry) {
        // One at a time, so it's always clear who a message is about.
        if (takingBack.value?.let { it.result == null } == true) return
        takingBack.value = TakingBack(entry)
        viewModelScope.launch { takingBack.value = TakingBack(entry, cancel(entry.userId)) }
    }

    /** The person has read how it went. */
    fun dismissResult() {
        if (takingBack.value?.result != null) takingBack.value = null
    }

    fun tryAgain() {
        signInAgain()
        tries.value++
    }

    companion object {
        fun factory(eventId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                val people = PeopleRepository(dependencies.database)
                PeopleViewModel(
                    event = EventRepository(dependencies.database).event(eventId),
                    people = people.everyone(eventId),
                    signIn = dependencies.account.state,
                    minutes = Clock.systemUTC().minutes(),
                    cancel = { people.cancel(eventId, it) },
                    signInAgain = dependencies.account::signIn,
                )
            }
        }
    }
}
