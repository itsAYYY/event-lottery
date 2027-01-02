package io.github.itsayyy.eventlottery.draw

import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import java.time.Duration
import java.time.Instant

/** One result, from before someone turns it over until they've seen it. */
data class DrawnCard(
    /** The draw it's from. [ResultRepository.turnedOver] needs it. */
    val draw: Timestamp,
    val hasSpot: Boolean,
    /** The last moment for everyone who was picked in this draw. */
    val answerBy: Instant,
    /** Null for someone who was picked in an earlier draw, because the event only keeps the numbers of the latest one. */
    val size: DrawSize?,
    /** False when it was only for spots that had opened up again. */
    val isFirstRound: Boolean,
)

/** How many [names] were in a draw, and how many of them were [picked]. */
data class DrawSize(val names: Int, val picked: Int) {
    val isForEveryone: Boolean get() = picked >= names
}

/** The card that's face down for this person, or null when there's nothing to turn over. */
fun Event.cardFor(entry: Entry, now: Instant): DrawnCard? {
    val draw = faceDownResult(entry, now) ?: return null
    val isLatest = draw == drawnAt
    return DrawnCard(
        draw = draw,
        hasSpot = entry.status == EntryStatus.SELECTED,
        answerBy = draw.toInstant() + Duration.ofDays(answerDays.toLong()),
        size = DrawSize(drawnFrom, drawnNames).takeIf { isLatest && drawnFrom > 0 },
        // Somebody who wasn't picked was in a draw that had too few spots, so the first one filled all of them.
        isFirstRound = isLatest && drawnNames == spots,
    )
}
