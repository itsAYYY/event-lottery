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
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.whenSignedIn
import io.github.itsayyy.eventlottery.profile.SignIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** An event and everyone who shared where they were when they joined it. */
data class JoinPlaces(val event: Event, val people: List<Entry>)

/** Where people joined an event, for its organizers. */
@OptIn(ExperimentalCoroutinesApi::class)
class JoinMapViewModel(
    event: Flow<Live<Event?>>,
    people: Flow<Live<List<Entry>>>,
    signIn: Flow<SignIn>,
    /** Asks for the phone's ID again, after the first time failed. */
    private val signInAgain: () -> Unit,
) : ViewModel() {
    private val tries = MutableStateFlow(1)

    val state: StateFlow<Live<JoinPlaces>> = tries.flatMapLatest {
        signIn.whenSignedIn { _ -> combine(event, people, ::placesOf) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), Live.Loading)

    /** What the phone saved earlier isn't enough, because the map itself needs a connection too. */
    private fun placesOf(event: Live<Event?>, people: Live<List<Entry>>): Live<JoinPlaces> = when {
        event is Live.Failed -> event
        people is Live.Failed -> people
        event !is Live.Here || people !is Live.Here -> Live.Loading
        event.isOld || people.isOld -> Live.Failed(Problem.NoConnection)
        else -> event.value?.let { Live.Here(JoinPlaces(it, people.value)) } ?: Live.Failed(Problem.SomethingElse)
    }

    fun tryAgain() {
        signInAgain()
        tries.value++
    }

    companion object {
        fun factory(eventId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                JoinMapViewModel(
                    event = EventRepository(dependencies.database).event(eventId),
                    people = PeopleRepository(dependencies.database).withLocation(eventId),
                    signIn = dependencies.account.state,
                    signInAgain = dependencies.account::signIn,
                )
            }
        }
    }
}
