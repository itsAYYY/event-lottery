package io.github.itsayyy.eventlottery.alerts

import android.annotation.SuppressLint
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.answerDeadline
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.tasks.await

/**
 * Looks for new alerts while the app is closed, and shows them on the phone. It also reminds people a day
 * before their time to accept a spot runs out. The app has no server that could do this, so the phone has
 * to look by itself. [AlertCheckWorker] runs this.
 */
class AlertCheck(
    private val database: Database,
    private val account: PhoneAccount,
    private val memory: CheckMemory,
    private val notifications: PhoneNotifications,
    private val clock: Clock = Clock.systemUTC(),
) {
    suspend fun run() {
        // It doesn't wait for signing in. That happens when someone opens the app.
        val me = (account.state.value as? SignIn.Done)?.userId ?: return
        val profile = database.users.document(me).get(Source.SERVER).await().toObject<Profile>()
        val mayNotify = notifications.areAllowed && profile?.wantsNotifications != false
        showNewAlerts(me, mayNotify)
        if (mayNotify) remindToAnswer(me)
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
        // Also when they're turned off. Otherwise turning them on would bring all the old ones at once.
        new.lastOrNull()?.sentAt?.let { memory.rememberNewestAlert(me, it) }
    }

    @SuppressLint("MissingPermission") // Same here.
    private suspend fun remindToAnswer(me: String) {
        val unanswered = database.unansweredSpotsOf(me).get(Source.SERVER).await().toObjects<Entry>()
        // Spots that were answered or taken back drop out here, so this list never grows.
        val reminded = memory.remindedOf(me).intersect(unanswered.map { it.pick }.toSet()).toMutableSet()
        for (entry in unanswered.filter { it.pick !in reminded }) {
            val event = database.events.document(entry.eventId).get(Source.SERVER).await().toObject<Event>() ?: continue
            val deadline = event.answerDeadline(entry) ?: continue
            if (event.removed || !event.isLastDay(deadline)) continue
            notifications.remind(event, deadline, hasSeenResult = entry.seenDrawAt == entry.selectedAt)
            reminded += entry.pick
        }
        memory.rememberReminded(me, reminded)
    }

    private fun Event.isLastDay(deadline: Instant): Boolean {
        val now = clock.instant()
        // With one day to answer, the last day starts when they're picked, and they hear about that anyway.
        return answerDays > 1 && now >= deadline - ONE_DAY && now < deadline
    }

    /** Someone can be picked again for the same event, and then they need a new reminder. */
    private val Entry.pick: String get() = "$eventId ${selectedAt?.seconds}"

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
        val ONE_DAY: Duration = Duration.ofDays(1)
    }
}
