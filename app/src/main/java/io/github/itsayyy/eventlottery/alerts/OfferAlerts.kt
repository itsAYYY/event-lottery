package io.github.itsayyy.eventlottery.alerts

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.parts.BottomMessages
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn

/** Notices that someone joined a draw while the app is open, from whichever screen. */
class JustJoinedViewModel(entries: Flow<Live<List<Entry>>>, wantsAlerts: Flow<Live<Boolean>>, openedAt: Instant) : ViewModel() {
    // The phone's clock can be a little ahead of the server's.
    private val earliest = openedAt - Duration.ofMinutes(1)

    /** Not for someone who turned alerts off in their profile. They already chose. */
    val isTimeToOffer: StateFlow<Boolean> = combine(entries, wantsAlerts) { all, wants -> all.hasNewOne() && (wants as? Live.Here)?.value == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), false)

    private fun Live<List<Entry>>.hasNewOne() =
        (this as? Live.Here)?.value.orEmpty().any { entry -> entry.joinedAt?.toInstant()?.let { it > earliest } ?: false }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val (database, account) = (this[APPLICATION_KEY] as EventLotteryApp).dependencies.run { database to account }
                JustJoinedViewModel(
                    entries = EntryRepository(database, account).myEntries(),
                    wantsAlerts = AlertRepository(database, account).wantsNotifications(),
                    openedAt = Clock.systemUTC().instant(),
                )
            }
        }
    }
}

/** After the card has slammed down. */
private val AFTER_THE_SLAM = 1_900.milliseconds

/**
 * Offers to turn on alerts after someone's first join, once on each phone. That's the moment they make sense:
 * now there's a result to wait for. Android shows no notifications until someone says yes.
 */
@Composable
fun OfferAlerts(messages: BottomMessages) {
    val isTimeToOffer by viewModel<JustJoinedViewModel>(factory = JustJoinedViewModel.Factory).isTimeToOffer.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val words = LocalResources.current
    val memory = remember { OfferMemory(context) }
    val phone by rememberUpdatedState(
        rememberPhoneAlerts(onAnswer = { isAllowed ->
            messages.show(words.getString(if (isAllowed) R.string.alerts_now_on else R.string.alerts_now_off))
        }),
    )

    LaunchedEffect(isTimeToOffer) {
        if (!isTimeToOffer || phone.areAllowed || memory.wasOffered) return@LaunchedEffect
        delay(AFTER_THE_SLAM)
        // Another message may have Undo on it, so this one waits for its turn.
        snapshotFlow { messages.current }.first { it == null }
        memory.rememberOffer()
        messages.show(words.getString(R.string.alerts_offer), words.getString(R.string.alerts_turn_on), onAction = { phone.ask() })
    }
}

/** Remembers on this phone that someone got the offer. */
private class OfferMemory(context: Context) {
    private val notes = context.getSharedPreferences("offering-alerts", Context.MODE_PRIVATE)

    val wasOffered: Boolean get() = notes.getBoolean(KEY, false)

    fun rememberOffer() = notes.edit { putBoolean(KEY, true) }

    private companion object {
        const val KEY = "offered"
    }
}
