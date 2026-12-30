package io.github.itsayyy.eventlottery.alerts

import android.annotation.SuppressLint
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Clock
import kotlinx.coroutines.tasks.await

/**
 * Looks for new alerts while the app is closed, and shows them on the phone. It also reminds people a day
 * before their time to accept a spot runs out, and nudges organizers when there's something they can do. The app has no server that could do this, so the phone has
 * to look by itself. [AlertCheckWorker] runs this.
 */
class AlertCheck(
    private val database: Database,
    private val account: PhoneAccount,
    private val memory: CheckMemory,
    private val notifications: PhoneNotifications,
    private val nudges: NudgeRepository,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val reminders = Reminders(database, memory, notifications, clock)

    suspend fun run() {
        // It doesn't wait for signing in. That happens when someone opens the app.
        val me = (account.state.value as? SignIn.Done)?.userId ?: return
        val profile = database.users.document(me).get(Source.SERVER).await().toObject<Profile>()
        val mayNotify = notifications.areAllowed && profile?.wantsNotifications != false
        showNewAlerts(me, mayNotify)
        if (mayNotify) {
            reminders.show(me)
            showNewNudges(me)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun showNewNudges(me: String) {
        val current = nudges.nudgesNow()
        val shown = memory.nudgedOf(me)
        current.filter { it.id !in shown }.forEach { notifications.show(it, clock.instant()) }
        memory.rememberNudged(me, current.map(Nudge::id).toSet())
    }

    @SuppressLint("MissingPermission") // That's what mayNotify is about.
    private suspend fun showNewAlerts(me: String, mayNotify: Boolean) {
        val newestSeen = memory.newestAlert(me)
        if (newestSeen == null) {
            // Someone who logs in on a new phone shouldn't hear everything again that they ever got.
            memory.rememberNewestAlert(me, newestSentTo(me) ?: BEFORE_ANY_ALERT)
            return
        }
        val new = database.alerts(me)
            .whereGreaterThan("sentAt", newestSeen)
            .orderBy("sentAt")
            .get(Source.SERVER)
            .await()
            .toObjects<Alert>()
        if (mayNotify) new.filter { it.readAt == null }.forEach(notifications::show)
        reminders.expectFor(me, unpickedIn = new.filter { it.kind == AlertKind.NOT_CHOSEN }.map { it.eventId })
        // Also when they're turned off. Otherwise turning them on would bring all the old ones at once.
        new.lastOrNull()?.sentAt?.let { memory.rememberNewestAlert(me, it) }
    }

    private suspend fun newestSentTo(me: String): Timestamp? =
        database.alerts(me)
            .orderBy("sentAt", Query.Direction.DESCENDING)
            .limit(1)
            .get(Source.SERVER)
            .await()
            .toObjects<Alert>()
            .firstOrNull()
            ?.sentAt

    private companion object {
        val BEFORE_ANY_ALERT = Timestamp(0, 0)
    }
}
