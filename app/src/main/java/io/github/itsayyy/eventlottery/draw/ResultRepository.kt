package io.github.itsayyy.eventlottery.draw

import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import java.time.Instant

/**
 * The draw whose result is still face down for this person, or null when there's nothing to turn over.
 *
 * It's the same whether they were picked or not, so "Your result is ready" gives nothing away. A replacement
 * draw brings a new result for everyone who was in it. Someone whose time to answer is over has nothing to
 * turn over, because the card would show a spot they can't take any more.
 */
fun Event.faceDownResult(entry: Entry, now: Instant): Timestamp? {
    val latest = when (entry.status) {
        EntryStatus.SELECTED -> entry.selectedAt.takeUnless { isTooLate(entry, now) }
        EntryStatus.WAITING -> drawnAt?.takeIf { entry.wasInDrawAt(it) }
        // They answered, or their spot is gone.
        EntryStatus.ENROLLED, EntryStatus.CANCELLED -> null
    }
    return latest.takeIf { it != entry.seenDrawAt && !removed }
}

/** An organizer can open joining again after a draw. Whoever joins then has no result yet. */
private fun Entry.wasInDrawAt(draw: Timestamp): Boolean = joinedAt != null && joinedAt < draw

/** Remembers which results people have turned over. */
class ResultRepository(private val database: Database) {
    /**
     * Saves that the person using this phone turned over the result of [draw], which comes from
     * [faceDownResult]. Take it when the card starts to turn, so it's the result they really saw.
     *
     * The screen doesn't have to wait for this. The phone knows it right away, and without a connection it's
     * sent later. If names were drawn again in the meantime, the database refuses it. That isn't a problem to
     * tell anyone about: they have a new result, and it's face down.
     */
    fun turnedOver(entry: Entry, draw: Timestamp) {
        database.entry(entry.eventId, entry.userId).update("seenDrawAt", draw)
    }
}
