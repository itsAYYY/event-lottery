package io.github.itsayyy.eventlottery.alerts

import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest

/** What organizers told the person using this phone. */
class AlertRepository(private val database: Database, private val account: PhoneAccount) {
    /** All of it, with the newest first. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun myAlerts(): Flow<Live<List<Alert>>> = account.userId.flatMapLatest { userId ->
        database.alerts(userId).orderBy("sentAt", Query.Direction.DESCENDING).live { found ->
            // An alert that was just opened has no time from the server yet. Without an estimate it would
            // stay unread for as long as there's no connection.
            found.toObjects(Alert::class.java, ServerTimestampBehavior.ESTIMATE)
        }
    }

    /**
     * Remembers that someone has seen an alert. It doesn't wait for the server, so it also works without a
     * connection. The phone passes it on later.
     */
    suspend fun markAsRead(alert: Alert) {
        if (alert.readAt != null) return
        val mine = database.alerts(account.userId.first())
        mine.document(alert.id).update("readAt", FieldValue.serverTimestamp())
    }
}
