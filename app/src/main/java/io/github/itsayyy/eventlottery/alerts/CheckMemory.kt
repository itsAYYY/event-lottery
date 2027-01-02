package io.github.itsayyy.eventlottery.alerts

import android.content.Context
import androidx.core.content.edit
import com.google.firebase.Timestamp
import java.time.Instant

/** What the background check already got to on this phone, separately for each person who used it. */
class CheckMemory(context: Context) {
    private val notes = context.getSharedPreferences("alert-check", Context.MODE_PRIVATE)

    /** When the newest alert was sent that a check has seen, or null before the first check. */
    fun newestAlert(userId: String): Timestamp? =
        notes.getString("newest:$userId", null)?.let { Timestamp(Instant.parse(it)) }

    fun rememberNewestAlert(userId: String, sentAt: Timestamp) =
        notes.edit { putString("newest:$userId", sentAt.toInstant().toString()) }

    /** The unanswered spots this person was already reminded of. */
    fun remindedOf(userId: String): Set<String> = notes.getStringSet("reminded:$userId", null).orEmpty()

    fun rememberReminded(userId: String, spots: Set<String>) = notes.edit { putStringSet("reminded:$userId", spots) }

    /** Spots that were waiting for this person's answer at the last check. */
    fun waitingOf(userId: String): Set<String> = notes.getStringSet("waiting:$userId", null).orEmpty()

    fun rememberWaiting(userId: String, spots: Set<String>) = notes.edit { putStringSet("waiting:$userId", spots) }

    /** Lost spots this person already heard about, for as long as they're still saved as waiting for an answer. */
    fun toldOf(userId: String): Set<String> = notes.getStringSet("told:$userId", null).orEmpty()

    fun rememberTold(userId: String, spots: Set<String>) = notes.edit { putStringSet("told:$userId", spots) }

    /** The nudges this phone already showed, as long as they're still true. */
    fun nudgedOf(userId: String): Set<String> = notes.getStringSet("nudged:$userId", null).orEmpty()

    fun rememberNudged(userId: String, nudges: Set<String>) = notes.edit { putStringSet("nudged:$userId", nudges) }

    /** The events whose draw this person wasn't picked in, with the time to look at each one again. */
    fun unpickedOf(userId: String): Map<String, Instant> =
        notes.getStringSet("unpicked:$userId", null).orEmpty().associate { saved ->
            val (eventId, checkAt) = saved.split(' ')
            eventId to Instant.parse(checkAt)
        }

    fun rememberUnpicked(userId: String, events: Map<String, Instant>) =
        notes.edit { putStringSet("unpicked:$userId", events.map { (eventId, checkAt) -> "$eventId $checkAt" }.toSet()) }
}
