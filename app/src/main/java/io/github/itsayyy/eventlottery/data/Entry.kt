package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ServerTimestamp

/** One person's place in one event's draw, saved in `events/{event}/entries/{person}`. */
data class Entry(
    val userId: String = "",
    val eventId: String = "",
    val name: String = "",
    val email: String = "",
    val status: EntryStatus = EntryStatus.WAITING,
    @ServerTimestamp val joinedAt: Timestamp? = null,
    val location: GeoPoint? = null,
    val selectedAt: Timestamp? = null,
    val answeredAt: Timestamp? = null,
    val cancelledBy: CancelledBy? = null,
    /** Which draw's result they have turned over. It's the time of that draw, or null if they never have. */
    val seenDrawAt: Timestamp? = null,
)

/** The names are saved in the database as they are here, so renaming one needs a change there too. */
enum class EntryStatus {
    /** In the draw. People who weren't picked stay here, because there could be another round. */
    WAITING,

    /** Picked, and hasn't answered yet. */
    SELECTED,

    /** Accepted, so they're going. */
    ENROLLED,

    /** Was picked but isn't going. [Entry.cancelledBy] says why. */
    CANCELLED,
}

enum class CancelledBy { ENTRANT, ORGANIZER, NO_ANSWER }
