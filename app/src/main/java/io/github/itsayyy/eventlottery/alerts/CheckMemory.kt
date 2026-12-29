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
}
