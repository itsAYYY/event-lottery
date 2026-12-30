package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.organizing.InviteCodeRepository
import io.github.itsayyy.eventlottery.organizing.InviteScan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Where scanning a code has got to. */
sealed interface Scanning {
    data object Looking : Scanning

    /** The last code wasn't one of ours. The camera keeps looking for one that is. */
    data object NotOurs : Scanning

    /** Turning a private event's code into an invite. */
    data object Checking : Scanning

    /** The event's page can open. */
    data class Found(val eventId: String) : Scanning

    /** It was a private event's code, but it didn't lead to an invite. */
    data class CouldNotInvite(val why: InviteScan) : Scanning
}

/** Decides what happens with the codes that the camera sees. */
class ScanViewModel(private val invite: suspend (ScannedInvite) -> InviteScan) : ViewModel() {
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
            is Scan.EventCode -> current.value = Scanning.Found(scan.eventId)
            is Scan.InviteCode -> accept(scan.invite)
        }
    }

    private fun accept(scanned: ScannedInvite) {
        current.value = Scanning.Checking
        viewModelScope.launch {
            current.value = when (val result = invite(scanned)) {
                InviteScan.Invited, InviteScan.CanAlreadySee -> Scanning.Found(scanned.eventId)
                InviteScan.NoLongerWorks, InviteScan.NoConnection, InviteScan.SomethingElse -> Scanning.CouldNotInvite(result)
            }
        }
    }

    /** After a problem, and after opening the event's page, so coming back doesn't open it again. */
    fun lookAgain() {
        if (current.value != Scanning.Checking) current.value = Scanning.Looking
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                ScanViewModel(InviteCodeRepository(dependencies.database, dependencies.account)::scan)
            }
        }
    }
}
