package io.github.itsayyy.eventlottery.profile

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import io.github.itsayyy.eventlottery.data.Database
import kotlinx.coroutines.tasks.await

/** Counts the draws and events that belong to an ID, for the question before switching to another account. */
class GuestThings(private val database: Database) {
    suspend fun count(userId: String): AccountResult = try {
        // Straight from the server, because an empty copy on the phone would wrongly say there's nothing.
        val draws = database.entriesOf(userId).get(Source.SERVER).await()
        val events = database.eventsOrganizedBy(userId).get(Source.SERVER).await()
        AccountResult.LeavesBehind(
            draws = draws.size(),
            events = events.count { it.getBoolean("removed") == false },
        )
    } catch (failure: FirebaseFirestoreException) {
        if (failure.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
            AccountResult.Problem.NoConnection
        } else {
            AccountResult.Problem.SomethingElse
        }
    }
}
