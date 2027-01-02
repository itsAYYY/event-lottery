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
 * Looks for new alerts while the app is closed, and shows them on the phone. It also reminds people before their time
 * to accept a spot runs out, tells them when they lost it, and nudges organizers when there's something they can do.
 * The app has no server that could do this, so the phone has to look by itself. [AlertCheckWorker] runs this.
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
    private val lostSpots = LostSpots(database, memory, notifications)

    suspend fun run() {
        // It doesn't wait for signing in. That happens when someone opens the app.
        val me = (account.state.value as? SignIn.Done)?.userId ?: return
        val profile = database.users.document(me).get(Source.SERVER).await().toObject<Profile>()
        val mayNotify = notifications.areAllowed && profile?.wantsNotifications != false
        val newestSeen = memory.newestAlert(me)
        val new = newestSeen?.let { alertsSince(me, it) }.orEmpty()
        val unanswered = database.unansweredSpots(me)
        // Someone who logs in on a new phone shouldn't hear everything again that they ever got.
        val isFirstCheck = newestSeen == null
        val justPickedIn = new.filter { it.kind == AlertKind.CHOSEN }.map { it.eventId }.toSet()
        val lost = lostSpots.check(me, unanswered, justPickedIn, mayNotify && !isFirstCheck, clock.instant())
        if (isFirstCheck) {
            memory.rememberNewestAlert(me, newestSentTo(me) ?: BEFORE_ANY_ALERT)
        } else {
            showNew(me, new, lost, mayNotify)
        }
        if (mayNotify) {
            reminders.show(me, unanswered)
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
    private fun showNew(me: String, new: List<Alert>, lostIn: Set<String>, mayNotify: Boolean) {
        // A result with a spot that's already gone has nothing left to turn over. They only hear that it's gone.
        val current = new.filterNot { it.kind == AlertKind.CHOSEN && it.eventId in lostIn }
        if (mayNotify) current.filter { it.readAt == null }.forEach(notifications::show)
        reminders.expectFor(me, unpickedIn = new.filter { it.kind == AlertKind.NOT_CHOSEN }.map { it.eventId })
        // Also when they're turned off. Otherwise turning them on would bring all the old ones at once.
        new.lastOrNull()?.sentAt?.let { memory.rememberNewestAlert(me, it) }
    }

    private suspend fun alertsSince(me: String, newestSeen: Timestamp): List<Alert> =
        database.alerts(me)
            .whereGreaterThan("sentAt", newestSeen)
            .orderBy("sentAt")
            .get(Source.SERVER)
            .await()
            .toObjects<Alert>()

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
