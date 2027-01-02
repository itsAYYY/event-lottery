package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.Event
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** For opening it from an event's page. From Profile there's nothing to look up. */
class HowItWorksViewModel(
    event: Flow<Live<Event?>>,
    me: Flow<String>,
    minutes: Flow<Instant>,
) : ViewModel() {
    val state: StateFlow<HowItWorksState> = combine(event, me, minutes) { event, me, now ->
        // When it won't load, the page explains everything without it.
        val found = (event as? Live.Here)?.value
        HowItWorksState(found, found?.takeUnless { me in it.organizerIds }?.chances(now))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), HowItWorksState())

    companion object {
        fun factory(eventId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                HowItWorksViewModel(EventRepository(dependencies.database).event(eventId), dependencies.account.userId, Clock.systemUTC().minutes())
            }
        }
    }
}

/** [eventId] is empty when it's opened from Profile. */
@Composable
fun HowItWorksScreen(eventId: String, navController: NavController) {
    val onBack: () -> Unit = { navController.popBackStack() }
    if (eventId.isEmpty()) return HowItWorksPage(HowItWorksState(), onBack)
    val model: HowItWorksViewModel = viewModel(factory = HowItWorksViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    HowItWorksPage(state, onBack)
}
