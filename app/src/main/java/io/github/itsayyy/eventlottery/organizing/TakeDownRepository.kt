package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.alerts.MessageRepository
import io.github.itsayyy.eventlottery.alerts.Sending
import io.github.itsayyy.eventlottery.alerts.asAlert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.draw.tryAgainWhenRefused
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await

/** Takes events down for good, and tells the people who joined. */
class TakeDownRepository(
    private val database: Database,
    private val account: PhoneAccount,
    private val messages: MessageRepository = MessageRepository(database, account),
) {
    /** How many people would get an alert. Null when nobody can say, like without a connection. */
    suspend fun peopleToTell(eventId: String): Int? = try {
        account.userId.first()
        database.entries(eventId).count().get(AggregateSource.SERVER).await().count.toInt()
    } catch (_: FirebaseFirestoreException) {
        null
    }

    /**
     * Takes an event down and tells everyone who joined with [text], whatever happened to their place in the
     * draw. It can't be undone, so warn the owner first.
     *
     * Only the owner can do this. If they deleted their profile, co-organizers can once everyone who was asked
     * said no, and so can the last one who is left. After [Sending.Failed] the event is still up.
     */
    suspend fun takeDown(eventId: String, text: String): Sending {
        val me = account.userId.first()
        return try {
            // Before anything changes, so the alerts can go into the phone's queue right after the event is down.
            val people = database.entries(eventId).get(Source.SERVER).await().toObjects<Entry>().map { it.userId }
            val logId = database.alertLog.document().id
            val line = tryAgainWhenRefused {
                database.firestore.runTransaction { it.takeDown(eventId, me, people.size, logId, text) }.await()
            }
            // Another organizer's phone can have done it a moment ago. It also told everyone.
            if (line == null) Sending.NobodyThere else messages.deliver(line.asAlert(logId), people)
        } catch (failure: FirebaseFirestoreException) {
            Sending.Failed(failure.problem)
        }
    }

    private fun Transaction.takeDown(eventId: String, me: String, people: Int, logId: String, text: String): AlertLogLine? {
        val place = database.events.document(eventId)
        val event = get(place).toObject<Event>()
        val name = get(database.users.document(me)).toObject<Profile>()?.name.orEmpty()
        if (event == null || event.removed) return null

        val line = AlertLogLine(
            eventId = eventId,
            eventName = event.name,
            senderId = me,
            senderName = name,
            kind = AlertKind.EVENT_REMOVED,
            audience = Audience.EVERYONE,
            text = text.trim(),
            recipients = people,
        )
        update(place, "removed", true)
        if (people > 0) set(database.alertLog.document(logId), line)
        // Nobody has to answer for an event that's gone.
        if (event.ownerId == me) delete(database.handovers.document(eventId))
        return line
    }
}
