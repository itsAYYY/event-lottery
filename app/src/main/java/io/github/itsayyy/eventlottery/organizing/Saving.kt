package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Transaction
import io.github.itsayyy.eventlottery.data.Database
import kotlinx.coroutines.tasks.await

/** How saving something went. */
sealed interface Saving {
    data object Done : Saving

    data class Failed(val why: Reason) : Saving

    enum class Reason {
        NoConnection,

        /** They haven't filled in their profile yet, and other people need to see who this is from. */
        NoProfile,

        /** Someone else changed the event in the meantime, and these changes don't fit it any more. */
        EventChanged,

        SomethingElse,
    }
}

/**
 * Runs [save] with a connection or not at all. A transaction never waits for the connection to come
 * back, so nobody is told that something was saved while it's still only on their phone.
 *
 * [save] can run more than once, so it can't change anything outside the database.
 */
internal suspend fun Database.saveOnline(save: (Transaction) -> Saving): Saving = try {
    firestore.runTransaction(save).await()
} catch (problem: FirebaseFirestoreException) {
    Saving.Failed(
        when (problem.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE -> Saving.Reason.NoConnection
            else -> Saving.Reason.SomethingElse
        },
    )
}
