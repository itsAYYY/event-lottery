package io.github.itsayyy.eventlottery.organizing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.stateIn

/** Keeps a private event's QR code fresh while it's on the screen, and makes a new one when it's opened again. */
class InviteCodeViewModel(codes: Flow<ShownCode>) : ViewModel() {
    val code: StateFlow<ShownCode> = codes.stateIn(
        viewModelScope,
        // Turning the phone takes less than this, so the code stays. After a longer break the old one is forgotten.
        SharingStarted.WhileSubscribed(stopTimeout = 5.seconds, replayExpiration = Duration.ZERO),
        ShownCode.Making,
    )

    companion object {
        fun factory(eventId: String) = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                InviteCodeViewModel(InviteCodeRepository(dependencies.database, dependencies.account).codesFor(eventId))
            }
        }
    }
}
