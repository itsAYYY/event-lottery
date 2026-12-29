package io.github.itsayyy.eventlottery.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

/**
 * Where everything is saved. Repositories use this instead of typing collection names, so a name is
 * only written once.
 */
class Database(val firestore: FirebaseFirestore) {
    val events: CollectionReference get() = firestore.collection("events")
    val users: CollectionReference get() = firestore.collection("users")
    val posters: CollectionReference get() = firestore.collection("posters")
    val admins: CollectionReference get() = firestore.collection("admins")
    /** One for each event that's being handed over, with the event's ID. */
    val handovers: CollectionReference get() = firestore.collection("handovers")
    val moves: CollectionReference get() = firestore.collection("moves")
    val alertLog: CollectionReference get() = firestore.collection("alertLog")

    fun alerts(userId: String): CollectionReference = users.document(userId).collection("alerts")

    /** People who can be found by [contact], which comes from [Profile.contacts]. */
    fun peopleWith(contact: String): CollectionReference =
        firestore.collection("contacts").document(contact).collection("people")

    fun entries(eventId: String): CollectionReference = events.document(eventId).collection("entries")

    fun entry(eventId: String, userId: String): DocumentReference = entries(eventId).document(userId)

    fun invites(eventId: String): CollectionReference = events.document(eventId).collection("invites")

    fun invite(eventId: String, userId: String): DocumentReference = invites(eventId).document(userId)

    /** The QR codes of a private event. Each one's ID is its secret. */
    fun codes(eventId: String): CollectionReference = events.document(eventId).collection("codes")

    fun comments(eventId: String): CollectionReference = events.document(eventId).collection("comments")

    /** The events people see when they browse, with the ones closing soonest first. */
    fun publicEvents(): Query = events
        .whereEqualTo("inviteOnly", false)
        .whereEqualTo("removed", false)
        .orderBy("registrationClosesAt")

    /** Every event this person owns or co-organizes. */
    fun eventsOrganizedBy(userId: String): Query = events
        .whereArrayContains("organizerIds", userId)
        .orderBy("startsAt", Query.Direction.DESCENDING)

    /** Every draw this person joined, newest first. */
    fun entriesOf(userId: String): Query = firestore.collectionGroup("entries")
        .whereEqualTo("userId", userId)
        .orderBy("joinedAt", Query.Direction.DESCENDING)

    /** The draws where this person was picked and hasn't answered yet. */
    fun unansweredSpotsOf(userId: String): Query = firestore.collectionGroup("entries")
        .whereEqualTo("userId", userId)
        .whereEqualTo("status", EntryStatus.SELECTED)

    fun invitesOf(userId: String): Query = firestore.collectionGroup("invites")
        .whereEqualTo("userId", userId)
        .orderBy("invitedAt", Query.Direction.DESCENDING)

    fun commentsBy(userId: String): Query = firestore.collectionGroup("comments").whereEqualTo("authorId", userId)

    /** Comments on every event, for admins. */
    fun allComments(): Query = firestore.collectionGroup("comments")
        .orderBy("createdAt", Query.Direction.DESCENDING)
}
