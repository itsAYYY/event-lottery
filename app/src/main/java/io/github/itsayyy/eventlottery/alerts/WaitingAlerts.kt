package io.github.itsayyy.eventlottery.alerts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Counts the alerts that need an answer, for the bar. Suggestions and old news don't count. */
class WaitingAlertsViewModel(news: Flow<Live<List<AlertRow>>>) : ViewModel() {
    val count: StateFlow<Int> = news
        .map { rows -> (rows as? Live.Here)?.value.orEmpty().count { it.news.needsAnswer } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), 0)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                WaitingAlertsViewModel(MyNews(dependencies.database, dependencies.account).rows())
            }
        }
    }
}

@Composable
fun rememberWaitingAlerts(): State<Int> =
    viewModel<WaitingAlertsViewModel>(factory = WaitingAlertsViewModel.Factory).count.collectAsStateWithLifecycle()
