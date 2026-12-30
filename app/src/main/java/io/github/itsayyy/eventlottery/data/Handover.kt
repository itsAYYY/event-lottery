package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.ServerTimestamp
import java.time.Duration
import java.time.Instant

/** The owner of an event asking co-organizers to take it over, saved in `handovers`. doc/database.md explains it. */
data class Handover(
    /** Same as the event's. */
    @DocumentId val id: String = "",
    /** Who to ask, in order. */
    val people: List<String> = emptyList(),
    val answerHours: Int = 24,
    /** The first place in [people] that hasn't said no. Time can have moved it further, see [turnAt]. */
    val turn: Int = 0,
    @ServerTimestamp val turnStartedAt: Timestamp? = null,
    val askText: String = "",
    val refusedText: String = "",
    val logId: String = "",
)

/** Where a handover stands. */
sealed interface Turn {
    /** Only this person is asked, until [until]. */
    data class Of(val userId: String, val until: Instant) : Turn

    data object EveryoneSaidNo : Turn

    /** The event started (see [nextStart]) or was removed, so nobody is asked anymore. */
    data object Stopped : Turn
}

/**
 * Whose turn it is at [now]. Nobody saves this, because there's no server that could do it when someone's time
 * runs out. The database rules work it out in the same way, so a phone with the wrong time can't take over.
 */
fun Handover.turnAt(now: Instant, event: Event): Turn {
    // Null for a moment on the phone that just started it, until the server has filled it in.
    val firstAsked = turnStartedAt?.toInstant() ?: now
    val eventStart = event.nextStart(firstAsked)
    if (event.removed || now >= eventStart) return Turn.Stopped
    return people.withIndex().drop(turn).firstNotNullOfOrNull { (place, userId) ->
        val timeIsUp = firstAsked + Duration.ofHours((place - turn + 1L) * answerHours)
        val canAnswer = userId in event.organizerIds && now < timeIsUp
        if (canAnswer) Turn.Of(userId, minOf(timeIsUp, eventStart)) else null
    } ?: Turn.EveryoneSaidNo
}

/** The most hours that each of [people] can get, so that all of them fit before the event starts. Can be 0. */
fun Event.mostAnswerHours(people: Int, now: Instant): Int =
    (Duration.between(now, nextStart(now)).toHours() / people).coerceAtLeast(0).toInt()

/** Whether the owner deleted their profile while others were asked to take over. */
val Event.ownerLeft: Boolean get() = ownerId !in organizerIds
