package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.isOver
import io.github.itsayyy.eventlottery.data.nextStart
import io.github.itsayyy.eventlottery.data.registrationAt
import java.time.Instant

/** Everything someone has to do with, in the three parts that Mine shows. */
data class MyCards(
    /** Draws they're in, with the ones that need an answer first. */
    val joined: List<EventDetails> = emptyList(),
    /** Events they own or help with. */
    val running: List<EventDetails> = emptyList(),
    /** Over, removed, or without a place in the draw any more. */
    val earlier: List<EventDetails> = emptyList(),
) {
    /** No names were drawn yet, whether or not joining has closed. */
    val waiting: List<EventDetails> get() = joined.filter { it.standing is Standing.InDraw }

    val isEmpty: Boolean get() = joined.isEmpty() && running.isEmpty() && earlier.isEmpty()
}

fun cardsOf(joined: List<EventDetails>, running: List<EventDetails>, now: Instant): MyCards {
    val (earlier, current) = (joined + running).partition { it.isInThePast(now) }
    val (mine, theirs) = current.partition { it.standing is Standing.Organizer }
    return MyCards(
        joined = theirs.sortedWith(compareBy({ it.standing.place }, { (it.standing as? Standing.Picked)?.answerBy })),
        running = mine.sortedWith(compareBy({ !it.event.isTimeToDraw(now) }, { it.event.nextStart(now) })),
        earlier = earlier.sortedByDescending { it.event.startsAt },
    )
}

/** Joining has closed, somebody joined, and an organizer hasn't drawn the names yet. */
internal fun Event.isTimeToDraw(now: Instant): Boolean =
    drawnAt == null && waitingCount > 0 && registrationAt(now) == Registration.Closed

private fun EventDetails.isInThePast(now: Instant): Boolean = when (standing) {
    Standing.Removed, is Standing.GaveUpSpot, Standing.DidNotAnswer, Standing.CancelledByOrganizer -> true
    Standing.ResultReady, is Standing.Picked, is Standing.InDraw, Standing.NotPicked, Standing.Going, is Standing.Organizer, is Standing.NotIn -> event.isOver(now)
}

/** What someone has to do something about comes first, and what's settled comes last. */
private val Standing.place: Int
    get() = when (this) {
        Standing.ResultReady -> 0
        is Standing.Picked -> 1
        is Standing.InDraw -> 2
        Standing.NotPicked -> 3
        else -> 4
    }
