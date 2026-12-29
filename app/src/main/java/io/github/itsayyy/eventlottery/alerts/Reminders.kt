package io.github.itsayyy.eventlottery.alerts

import android.annotation.SuppressLint
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.answerDeadline
import io.github.itsayyy.eventlottery.draw.faceDownResult
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.tasks.await

/**
 * Reminds people a day before the time to accept a spot runs out.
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

    suspend fun show(me: String) {
        remindPicked(me)
        remindUnpicked(me)
    }

    private suspend fun remindPicked(me: String) {
        val unanswered = database.unansweredSpotsOf(me).get(Source.SERVER).await().toObjects<Entry>()
        // Spots that were answered or taken back drop out here, so this list never grows.
        val reminded = memory.remindedOf(me).intersect(unanswered.map { it.pick }.toSet()).toMutableSet()
        for (entry in unanswered.filter { it.pick !in reminded }) {
            val event = database.events.document(entry.eventId).read<Event>() ?: continue
            val deadline = event.answerDeadline(entry) ?: continue
            if (!event.hasReminder || clock.instant() !in lastDayBefore(deadline)) continue
            when (event.faceDownResult(entry, clock.instant())) {
                null -> notifications.remindToAccept(event, clock.instant(), deadline)
                else -> notifications.remindToTurn(event, deadline)
            }
            reminded += entry.pick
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
            val draw = event.faceDownResult(entry, now)
            if (draw == null || !event.hasReminder) return@mapNotNull null

            val deadline = draw.toInstant() + Duration.ofDays(event.answerDays.toLong())
            val lastDay = lastDayBefore(deadline)
            if (now < lastDay.start) return@mapNotNull eventId to lastDay.start
            if (now in lastDay) notifications.remindToTurn(event, deadline)
            null
        }
        memory.rememberUnpicked(me, later.toMap())
    }

    /** With one day to answer, the last day starts with the draw itself, and people hear about that anyway. */
    private val Event.hasReminder: Boolean get() = !removed && answerDays > 1

    private fun lastDayBefore(deadline: Instant): OpenEndRange<Instant> = (deadline - Duration.ofDays(1))..<deadline

    /** Someone can be picked again for the same event, and then they need a new reminder. */
    private val Entry.pick: String get() = "$eventId ${selectedAt?.seconds}"

    private suspend inline fun <reified T : Any> DocumentReference.read(): T? = get(Source.SERVER).await().toObject<T>()
}
