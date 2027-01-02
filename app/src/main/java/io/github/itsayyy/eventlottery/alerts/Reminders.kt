package io.github.itsayyy.eventlottery.alerts

import android.annotation.SuppressLint
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.answerDeadline
import io.github.itsayyy.eventlottery.draw.faceDownResult
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Reminds people before the time to accept a spot runs out. [hurriesFrom] says when.
 *
 * People find out whether they were picked by turning their card. If only those who were picked got a
 * reminder, getting one would give it away. So people who weren't picked get the same one at the same time,
 * as long as they haven't turned their card either.
 */
@SuppressLint("MissingPermission") // AlertCheck only asks for reminders when the phone allows notifications.
internal class Reminders(
    private val database: Database,
    private val memory: CheckMemory,
    private val notifications: PhoneNotifications,
    private val clock: Clock,
) {
    /** Remembers draws that someone wasn't picked in. Nothing in the database says that they need a reminder. */
    fun expectFor(me: String, unpickedIn: List<String>) {
        if (unpickedIn.isNotEmpty()) memory.rememberUnpicked(me, memory.unpickedOf(me) + unpickedIn.associateWith { Instant.EPOCH })
    }

    suspend fun show(me: String, unanswered: List<Spot>) {
        remindPicked(me, unanswered)
        remindUnpicked(me)
    }

    private fun remindPicked(me: String, unanswered: List<Spot>) {
        val now = clock.instant()
        // Spots that were answered or taken back drop out here, so this list never grows.
        val reminded = memory.remindedOf(me).intersect(unanswered.map { it.id }.toSet()).toMutableSet()
        for (spot in unanswered.filter { it.id !in reminded }) {
            val (event, entry) = spot
            val deadline = event.answerDeadline(entry) ?: continue
            if (event.removed || !event.isHurrying(deadline, now)) continue
            when (event.faceDownResult(entry, now)) {
                null -> notifications.remindToAccept(event, now, deadline)
                else -> notifications.remindToTurn(event, deadline)
            }
            reminded += spot.id
        }
        memory.rememberReminded(me, reminded)
    }

    private suspend fun remindUnpicked(me: String) {
        val now = clock.instant()
        val later = memory.unpickedOf(me).mapNotNull { (eventId, checkAt) ->
            // Until then there's nothing to look up, so waiting costs nothing.
            if (now < checkAt) return@mapNotNull eventId to checkAt
            val event = database.events.document(eventId).read<Event>() ?: return@mapNotNull null
            val entry = database.entry(eventId, me).read<Entry>() ?: return@mapNotNull null
            // Also null for a removed event.
            val draw = event.faceDownResult(entry, now) ?: return@mapNotNull null

            val deadline = draw.toInstant() + Duration.ofDays(event.answerDays.toLong())
            if (now < event.hurriesFrom(deadline)) return@mapNotNull eventId to event.hurriesFrom(deadline)
            if (event.isHurrying(deadline, now)) notifications.remindToTurn(event, deadline)
            null
        }
        memory.rememberUnpicked(me, later.toMap())
    }
}
