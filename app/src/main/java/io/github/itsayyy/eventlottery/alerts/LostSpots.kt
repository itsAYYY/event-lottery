package io.github.itsayyy.eventlottery.alerts

import android.annotation.SuppressLint
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.isOver
import io.github.itsayyy.eventlottery.draw.isTooLate
import java.time.Instant
import kotlinx.coroutines.tasks.await

/** A spot someone was picked for. */
internal data class Spot(val event: Event, val entry: Entry) {
    /** Someone can be picked again for the same event, and that's a new spot. */
    val id: String get() = "${entry.eventId} ${entry.selectedAt?.seconds}"
}

/** How someone who never answered lost their spot. */
enum class Loss { TimeRanOut, TakenBack }

/** Null while they can still answer, and when they answered themselves. */
internal fun Event.lossOf(entry: Entry, now: Instant): Loss? = when (entry.status) {
    EntryStatus.SELECTED -> if (isTooLate(entry, now)) Loss.TimeRanOut else null
    EntryStatus.CANCELLED -> when (entry.cancelledBy) {
        CancelledBy.NO_ANSWER -> Loss.TimeRanOut
        CancelledBy.ORGANIZER -> Loss.TakenBack
        CancelledBy.ENTRANT, null -> null
    }
    EntryStatus.WAITING, EntryStatus.ENROLLED -> null
}

/**
 * Tells people once when they lose a spot they hadn't answered for. Nothing is sent when that happens, so the phone
 * remembers which spots were waiting for an answer and looks what became of them.
 */
internal class LostSpots(private val database: Database, private val memory: CheckMemory, private val notifications: PhoneNotifications) {
    /**
     * [unanswered] are the spots that are still saved as waiting for an answer, also when it's too late for one.
     * [justPickedIn] are the events whose draw the phone only hears about now. Gives back which of those are lost
     * already, because then there's no result left to turn over.
     */
    @SuppressLint("MissingPermission") // That's what mayNotify is about.
    suspend fun check(me: String, unanswered: List<Spot>, justPickedIn: Set<String>, mayNotify: Boolean, now: Instant): Set<String> {
        val told = memory.toldOf(me)
        val waiting = memory.waitingOf(me)
        val stillSaved = unanswered.map { it.id }.toSet()
        val changed = (waiting - stillSaved).map { it.substringBefore(' ') } + justPickedIn
        val others = (changed.toSet() - unanswered.map { it.event.id }.toSet())
            .mapNotNull { eventId -> database.spotIn(eventId, me) }
            // They can have been picked again since, and lost that one as well.
            .filter { it.id in waiting || it.event.id in justPickedIn }

        val lost = (unanswered + others).mapNotNull { spot -> spot.event.lossOf(spot.entry, now)?.let { spot to it } }
        // Nobody has to hear this about an event that's over or was removed.
        val news = lost.filter { (spot, _) -> spot.id !in told && !spot.event.removed && !spot.event.isOver(now) }
        // Also remembered when alerts are off. Otherwise turning them on would bring all the old ones at once.
        if (mayNotify) news.forEach { (spot, loss) -> notifications.spotIsGone(spot.event, loss) }

        val lostIds = lost.map { (spot, _) -> spot.id }.toSet()
        memory.rememberTold(me, lostIds intersect stillSaved)
        memory.rememberWaiting(me, stillSaved - lostIds)
        return lost.map { (spot, _) -> spot.event.id }.toSet() intersect justPickedIn
    }
}

/** From the server, like everything the background check reads. */
internal suspend fun Database.unansweredSpots(me: String): List<Spot> =
    unansweredSpotsOf(me).get(Source.SERVER).await().toObjects<Entry>()
        .mapNotNull { entry -> events.document(entry.eventId).read<Event>()?.let { Spot(it, entry) } }

private suspend fun Database.spotIn(eventId: String, me: String): Spot? {
    val event = events.document(eventId).read<Event>() ?: return null
    return entry(eventId, me).read<Entry>()?.let { Spot(event, it) }
}

internal suspend inline fun <reified T : Any> DocumentReference.read(): T? = get(Source.SERVER).await().toObject<T>()
