package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.ServerTimestamp

/** An event's poster and how it sits on the card, saved in `posters/{event}`. */
data class Poster(
    val eventId: String = "",
    val image: Blob = Blob.fromBytes(ByteArray(0)),
    val zoom: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    /** Written like #E8502A. */
    val background: String = "#FFFFFF",
    val corners: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
