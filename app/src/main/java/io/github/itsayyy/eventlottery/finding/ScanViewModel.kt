package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.organizing.InviteCodeRepository
import io.github.itsayyy.eventlottery.organizing.InviteScan
import java.time.Instant
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Where scanning a code has got to. */
sealed interface Scanning {
    data object Looking : Scanning

    /** The last code wasn't one of ours. The camera keeps looking for one that is. */
    data object NotOurs : Scanning

    /** Turning a private event's code into an invite. */
    data object Checking : Scanning

    /** It's an event's code. Its card is still on the way. */
    data class Found(val eventId: String) : Scanning

    /** The event's page can open. [card] is null when it took too long or couldn't be seen. The page says why. */
    data class Ready(val eventId: String, val card: ScannedCard?) : Scanning

    /** It was a private event's code, but it didn't lead to an invite. */
    data class CouldNotInvite(val why: InviteScan) : Scanning
}

/** The card that turns over when a code is found. [poster] is null for an event that has none. */
data class ScannedCard(val listed: ListedEvent, val poster: CardPicture.Poster? = null)

/** Decides what happens with the codes that the camera sees. */
class ScanViewModel(
    private val cardOf: suspend (eventId: String) -> ScannedCard? = { null },
    private val invite: suspend (ScannedInvite) -> InviteScan,
) : ViewModel() {
    private val current = MutableStateFlow<Scanning>(Scanning.Looking)

    val scanning: StateFlow<Scanning> = current.asStateFlow()

    /** Takes what [CodeReader] found in each picture. Call it on the main thread. */
    fun saw(scan: Scan) {
        // The same code is in one picture after the other, and it should only count once.
        val isLooking = current.value == Scanning.Looking || current.value == Scanning.NotOurs
        if (!isLooking) return
        when (scan) {
            Scan.NoCode -> Unit
            Scan.OtherCode -> current.value = Scanning.NotOurs
            is Scan.EventCode -> find(scan.eventId)
            is Scan.InviteCode -> accept(scan.invite)
        }
    }

    private fun accept(scanned: ScannedInvite) {
        current.value = Scanning.Checking
        viewModelScope.launch {
            when (val result = invite(scanned)) {
                InviteScan.Invited, InviteScan.CanAlreadySee -> find(scanned.eventId)
                InviteScan.NoLongerWorks, InviteScan.NoConnection, InviteScan.SomethingElse -> current.value = Scanning.CouldNotInvite(result)
            }
        }
    }

    private fun find(eventId: String) {
        current.value = Scanning.Found(eventId)
        viewModelScope.launch {
            current.value = Scanning.Ready(eventId, withTimeoutOrNull(LONGEST_WAIT) { cardOf(eventId) })
        }
    }

    /** After a problem. */
    fun lookAgain() {
        if (current.value is Scanning.CouldNotInvite) current.value = Scanning.Looking
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                val account = dependencies.account
                val events = EventRepository(dependencies.database)
                val entries = EntryRepository(dependencies.database, account)
                ScanViewModel(
                    cardOf = { scannedCard(events.event(it), entries.myEntry(it), events.poster(it), me = account.userId.first()) },
                    invite = InviteCodeRepository(dependencies.database, account)::scan,
                )
            }
        }

        /** The camera already showed them that it worked, so nobody waits long for the card. */
        private val LONGEST_WAIT = 1.seconds
    }
}

/** Waits for everything that's on the card, so it turns over once and then stays the same. */
internal suspend fun scannedCard(
    event: Flow<Live<Event?>>,
    myEntry: Flow<Live<Entry?>>,
    poster: Flow<Live<Poster?>>,
    me: String,
    now: Instant = Instant.now(),
): ScannedCard? {
    val found = (event.first { it != Live.Loading } as? Live.Here)?.value ?: return null
    val entries = myEntry.first { it != Live.Loading }.map { listOfNotNull(it) }
    val theirs = listed(Live.Here(listOf(found)), entries, now, me) as? Live.Here ?: return null
    val picture = if (found.hasPoster) (poster.first { it != Live.Loading } as? Live.Here)?.value else null
    return ScannedCard(theirs.value.single(), withContext(Dispatchers.Default) { picture?.unpackedFor(PosterSharpness.SmallCard) })
}
