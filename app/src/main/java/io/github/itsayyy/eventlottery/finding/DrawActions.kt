package io.github.itsayyy.eventlottery.finding

import com.google.firebase.firestore.GeoPoint
import io.github.itsayyy.eventlottery.draw.AnswerResult
import io.github.itsayyy.eventlottery.organizing.Saving
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What happens after someone taps a button. When it works, where they stand changes instead. */
sealed interface Action {
    data object None : Action

    data object Working : Action

    /** Waiting for the phone to say where it is. */
    data object FindingPhone : Action

    data object CouldNotFindPhone : Action

    data class CouldNotJoin(val why: JoinResult) : Action

    data class CouldNotLeave(val why: LeaveResult) : Action

    data class CouldNotAnswer(val why: AnswerResult) : Action

    /** They were a co-organizer until now, so there's nothing left for them on the event's page. */
    data object StoppedHelping : Action

    data class CouldNotStopHelping(val why: Saving.Reason) : Action
}

val Action.isBusy: Boolean get() = this == Action.Working || this == Action.FindingPhone

/** Joins and leaves draws, one thing at a time. The event's page and the events list both use it. */
class DrawActions(
    private val scope: CoroutineScope,
    /** Null when the phone can't tell where it is. */
    private val findPhone: suspend () -> GeoPoint?,
) {
    private val current = MutableStateFlow<Action>(Action.None)

    val action: StateFlow<Action> = current.asStateFlow()

    fun join(join: suspend (GeoPoint?) -> JoinResult) = act { join(null).asAction() }

    /** For events that ask for a location. The phone has to be allowed to say where it is. */
    fun joinWithLocation(join: suspend (GeoPoint?) -> JoinResult) = act(Action.FindingPhone) {
        when (val place = findPhone()) {
            null -> Action.CouldNotFindPhone
            else -> join(place).asAction()
        }
    }

    private fun JoinResult.asAction(): Action = when (this) {
        JoinResult.Joined, JoinResult.AlreadyIn -> Action.None
        else -> Action.CouldNotJoin(this)
    }

    fun leave(leave: suspend () -> LeaveResult) = act {
        when (val result = leave()) {
            LeaveResult.Left -> Action.None
            else -> Action.CouldNotLeave(result)
        }
    }

    fun act(meanwhile: Action = Action.Working, change: suspend () -> Action) {
        // A second tap while the first is still going would do the same thing twice.
        if (current.value.isBusy) return
        current.value = meanwhile
        scope.launch { current.value = change() }
    }

    /** The person has read why it didn't work. */
    fun dismissProblem() {
        if (!current.value.isBusy) current.value = Action.None
    }
}
