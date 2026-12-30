package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.data.Turn
import io.github.itsayyy.eventlottery.data.nextStart
import io.github.itsayyy.eventlottery.data.ownerLeft
import io.github.itsayyy.eventlottery.data.turnAt
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await

/**
 * Does what a server would do when someone's time to take over an event runs out. The app has no server, so every
 * organizer's phone looks at the saved times by itself: it tells its person when it's their turn, tells the owner
 * when everyone said no, and takes down an event that has nobody left.
 *
 * It runs with every background check, before looking for new alerts. It's safe to run twice, and on several
 * phones at once.
 */
class HandoverCheck(
    private val database: Database,
    private val account: PhoneAccount,
    private val takeDown: TakeDownRepository = TakeDownRepository(database, account),
    private val clock: Clock = Clock.systemUTC(),
) {
    /** Fails with a [FirebaseFirestoreException] when there's no connection. The next check does the rest. */
    suspend fun run() {
        // It doesn't wait for signing in. That happens when someone opens the app.
        val me = (account.state.value as? SignIn.Done)?.userId ?: return
        val now = clock.instant()
        database.eventsOrganizedBy(me).get(Source.SERVER).await().toObjects<Event>()
            // A handover ends when the event starts. A day later, some phone has tidied it up.
            .filter { !it.removed && it.nextStart(now) > now - Duration.ofDays(1) }
            .forEach { lookAt(it, me) }
    }

    /** The same for one event. */
    suspend fun lookAt(eventId: String) {
        val event = database.events.document(eventId).get(Source.SERVER).await().toObject<Event>() ?: return
        lookAt(event, account.userId.first())
    }

    private suspend fun lookAt(event: Event, me: String) {
        try {
            val handover = database.handovers.document(event.id).get(Source.SERVER).await().toObject<Handover>()
            if (handover != null) lookAt(handover, event, me)
        } catch (failure: FirebaseFirestoreException) {
            // Nobody can read a handover when it isn't their turn, and the rules don't say whether there is one.
            // It also happens when the time on this phone is wrong. The server's time counts.
            if (failure.problem != Problem.NotAllowed) throw failure
        }
    }

    private suspend fun lookAt(handover: Handover, event: Event, me: String) {
        val isOwner = event.ownerId == me
        when (val turn = handover.turnAt(clock.instant(), event)) {
            is Turn.Of -> if (turn.userId == me) tell(me, handover.askAlert(event))
            Turn.EveryoneSaidNo -> when {
                event.ownerLeft -> takeDown.takeDown(event.id, handover.refusedText)
                isOwner -> {
                    // The rules compare the alert with the handover, so it can't be deleted in the same save.
                    tell(me, handover.refusedAlert(event))
                    tidyUp(event)
                }
            }
            Turn.Stopped -> tidyUp(event)
        }
    }

    private suspend fun tell(me: String, alert: Alert) {
        val place = database.alerts(me).document(alert.id)
        database.firestore.runTransaction { transaction ->
            if (!transaction.get(place).exists()) transaction.set(place, alert)
        }.await()
    }

    private suspend fun tidyUp(event: Event) {
        database.saveOnline { transaction ->
            transaction.delete(database.handovers.document(event.id))
            Saving.Done
        }
    }
}
