package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.answerDeadline
import io.github.itsayyy.eventlottery.data.freeSpots
import io.github.itsayyy.eventlottery.data.ownerLeft
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.draw.faceDownResult
import java.time.Instant

/** Where someone stands with an event. It decides what the event's page says and which buttons it has. */
sealed interface Standing {
    data object Removed : Standing

    /**
     * They run this event, so they can't join it. [canTakeDown] is for the owner, and for the last one who's left
     * after the owner deleted their profile.
     */
    data class Organizer(val role: OrganizerRole, val canTakeDown: Boolean) : Standing

    data class NotIn(val registration: Registration) : Standing

    /** In the draw, and no names were drawn yet. [canComeBack] is whether they could join again after leaving. */
    data class InDraw(val canComeBack: Boolean) : Standing

    /**
     * Names were drawn, and this person's card is still face down. It's the same whether they were picked or not, so
     * nothing outside the result itself can give it away.
     */
    data object ResultReady : Standing

    /** Names were drawn without theirs. They're still in, because there could be another round. */
    data object NotPicked : Standing

    data class Picked(val answerBy: Instant) : Standing

    data object Going : Standing

    /** [canUndo] is whether there's still time, and the spot is still free. */
    data class GaveUpSpot(val canUndo: Boolean) : Standing

    data object DidNotAnswer : Standing

    data object CancelledByOrganizer : Standing
}

/** [entry] is null for someone who isn't in the draw. */
fun Event.standingOf(userId: String, entry: Entry?, now: Instant): Standing = when {
    removed -> Standing.Removed
    userId in organizerIds -> organizerStanding(userId)
    entry == null -> Standing.NotIn(registrationAt(now))
    faceDownResult(entry, now) != null -> Standing.ResultReady
    else -> when (entry.status) {
        EntryStatus.WAITING ->
            if (drawnAt == null) Standing.InDraw(canComeBack = registrationAt(now) == Registration.Open) else Standing.NotPicked
        EntryStatus.SELECTED -> deadlineOf(entry).let { if (now > it) Standing.DidNotAnswer else Standing.Picked(it) }
        EntryStatus.ENROLLED -> Standing.Going
        EntryStatus.CANCELLED -> when (entry.cancelledBy) {
            CancelledBy.NO_ANSWER -> Standing.DidNotAnswer
            CancelledBy.ORGANIZER -> Standing.CancelledByOrganizer
            CancelledBy.ENTRANT, null -> Standing.GaveUpSpot(canUndo = now <= deadlineOf(entry) && freeSpots > 0)
        }
    }
}

private fun Event.organizerStanding(userId: String): Standing.Organizer {
    val role = if (userId == ownerId) OrganizerRole.Owner else OrganizerRole.CoOrganizer
    return Standing.Organizer(role, canTakeDown = role == OrganizerRole.Owner || (ownerLeft && organizerIds.size == 1))
}

private fun Event.deadlineOf(entry: Entry): Instant = checkNotNull(answerDeadline(entry)) { "Picked without a time" }
