package io.github.itsayyy.eventlottery.alerts

import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest

/** What organizers told the person using this phone. */
@OptIn(ExperimentalCoroutinesApi::class)
class AlertRepository(private val database: Database, private val account: PhoneAccount) {
    /** All of it, with the newest first. */
    fun myAlerts(): Flow<Live<List<Alert>>> = account.userId.flatMapLatest { userId ->
        database.alerts(userId).orderBy("sentAt", Query.Direction.DESCENDING).live { found ->
            // An alert that was just opened has no time from the server yet. Without an estimate it would
            // stay unread for as long as there's no connection.
            found.toObjects(Alert::class.java, ServerTimestampBehavior.ESTIMATE)
        }
    }

    /**
     * Remembers that someone has seen these alerts just now, also the ones they saw before. It doesn't wait for
     * the server, so it also works without a connection. The phone passes it on later.
     */
    suspend fun markAsRead(alerts: List<Alert>) {
        val mine = database.alerts(account.userId.first())
        val batch = database.firestore.batch()
        alerts.forEach { batch.update(mine.document(it.id), "readAt", FieldValue.serverTimestamp()) }
        batch.commit()
    }

    /**
     * Deletes alerts for good, also without a connection. Nothing can bring them back, so a screen that offers
     * Undo has to wait with this until Undo is gone. The admins' log keeps its line.
     */
    suspend fun remove(alerts: List<Alert>) {
        val mine = database.alerts(account.userId.first())
        val batch = database.firestore.batch()
        alerts.forEach { batch.delete(mine.document(it.id)) }
        batch.commit()
    }

    /**
     * Deletes alerts for good, also without a connection. Nothing can bring them back, so a screen that offers
     * Undo has to wait with this until Undo is gone. The admins' log keeps its line.
     */
    suspend fun remove(alerts: List<Alert>) {
        val mine = database.alerts(account.userId.first())
        val batch = database.firestore.batch()
        alerts.forEach { batch.delete(mine.document(it.id)) }
        batch.commit()
    }

    /**
     * Whether this person's phone may notify them. It only decides about the phone. Their alerts are saved
     * either way, so someone who turns this off can still find out that they were picked.
     */
    fun wantsNotifications(): Flow<Live<Boolean>> = account.userId.flatMapLatest { userId ->
        // Without a profile, nobody has turned anything off yet.
        database.users.document(userId).live { it.toObject<Profile>()?.wantsNotifications ?: true }
    }

    /** Only works for someone with a profile, because that's where it's saved. Doesn't need a connection. */
    suspend fun setWantsNotifications(wants: Boolean) {
        database.users.document(account.userId.first()).update("wantsNotifications", wants)
    }
}
