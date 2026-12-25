package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

/** A comment on an event, saved in `events/{event}/comments`. */
data class Comment(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val text: String = "",
    val byOrganizer: Boolean = false,
    val createdAt: Timestamp? = null,
)
