package io.github.itsayyy.eventlottery.alerts

import android.content.Context
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Notices that someone joined a draw while the app is open, from whichever screen. */
class JustJoinedViewModel(entries: Flow<Live<List<Entry>>>, openedAt: Instant) : ViewModel() {
    // The phone's clock can be a little ahead of the server's.
    private val earliest = openedAt - Duration.ofMinutes(1)

    val hasJoined: StateFlow<Boolean> = entries
        .map { all ->
            (all as? Live.Here)?.value.orEmpty().any { entry -> entry.joinedAt?.toInstant()?.let { it > earliest } ?: false }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), false)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                JustJoinedViewModel(EntryRepository(dependencies.database, dependencies.account).myEntries(), Clock.systemUTC().instant())
            }
        }
    }
}

private enum class Offer { None, Ask, On, Off }

/** After the card has slammed down. */
private val AFTER_THE_SLAM = 1_900.milliseconds

/**
 * Offers to turn on alerts after someone's first join, once on each phone. That's the moment they make sense:
 * now there's a result to wait for. Android shows no notifications until someone says yes.
 */
@Composable
fun OfferAlerts(modifier: Modifier = Modifier) {
    val hasJoined by viewModel<JustJoinedViewModel>(factory = JustJoinedViewModel.Factory).hasJoined.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val memory = remember { OfferMemory(context) }
    var offer by rememberSaveable { mutableStateOf(Offer.None) }
    val phone = rememberPhoneAlerts(onAnswer = { isAllowed -> offer = if (isAllowed) Offer.On else Offer.Off })

    LaunchedEffect(hasJoined) {
        if (!hasJoined || phone.areAllowed || memory.wasOffered) return@LaunchedEffect
        delay(AFTER_THE_SLAM)
        memory.rememberOffer()
        offer = Offer.Ask
    }
    LaunchedEffect(offer) {
        if (offer == Offer.None) return@LaunchedEffect
        delay(if (offer == Offer.Ask) 10.seconds else AlertsViewModel.NOTE_TIME)
        offer = Offer.None
    }

    val place = modifier
        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = 22.dp)))
        .padding(start = 20.dp, end = 20.dp, bottom = 84.dp)
    when (offer) {
        Offer.None -> Unit
        Offer.Ask -> BottomMessage(
            stringResource(R.string.alerts_offer),
            place,
            action = stringResource(R.string.alerts_turn_on),
            onAction = {
                offer = Offer.None
                phone.ask()
            },
        )
        Offer.On -> BottomMessage(stringResource(R.string.alerts_now_on), place)
        Offer.Off -> BottomMessage(stringResource(R.string.alerts_now_off), place)
    }
}

private class OfferMemory(context: Context) {
    private val notes = context.getSharedPreferences("offering-alerts", Context.MODE_PRIVATE)

    val wasOffered: Boolean get() = notes.getBoolean(KEY, false)

    fun rememberOffer() = notes.edit { putBoolean(KEY, true) }

    private companion object {
        const val KEY = "offered"
    }
}
