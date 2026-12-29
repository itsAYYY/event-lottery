package io.github.itsayyy.eventlottery.alerts

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** How sending a message went. */
sealed interface Sending {
    data class Sent(val people: Int) : Sending

    /** The connection dropped halfway. The phone keeps what's left and sends it by itself later. */
    data class OnItsWay(val people: Int) : Sending

    data object NobodyThere : Sending

    data class Failed(val why: Problem) : Sending
}

/** Who gets a message to the people who were picked. */
enum class PickedPeople(internal val statuses: List<EntryStatus>) {
    /** Everyone who still has their spot. */
    Everyone(listOf(EntryStatus.SELECTED, EntryStatus.ENROLLED)),
    Accepted(listOf(EntryStatus.ENROLLED)),
    NotAnswered(listOf(EntryStatus.SELECTED)),
}

/**
 * Sends alerts from an organizer to people in their event. Each person gets their own copy, and every
 * message also gets one line in the log that admins read.
 */
class MessageRepository(
    private val database: Database,
    private val account: PhoneAccount,
    private val patience: Duration = 10.seconds,
) {
    suspend fun messageWaitingList(eventId: String, text: String): Sending =
        tellAll(eventId, AlertKind.MESSAGE, Audience.WAITING, listOf(EntryStatus.WAITING), text)

    /** People who were picked. Those who gave up their spot get [messageCancelled] instead. */
    suspend fun messageSelected(eventId: String, text: String, to: PickedPeople = PickedPeople.Everyone): Sending =
        tellAll(eventId, AlertKind.MESSAGE, Audience.SELECTED, to.statuses, text)

    /** Everyone who was picked but isn't going, whether they said no, were cancelled or ran out of time. */
    suspend fun messageCancelled(eventId: String, text: String): Sending =
        tellAll(eventId, AlertKind.MESSAGE, Audience.CANCELLED, listOf(EntryStatus.CANCELLED), text)

    /**
     * Tells the people who were just drawn. It takes their IDs, because everyone picked in an earlier round
     * is still selected and has already heard.
     */
    suspend fun tellChosen(eventId: String, people: List<String>, text: String): Sending = try {
        tell(people, eventId, AlertKind.CHOSEN, Audience.SELECTED, text)
    } catch (failure: FirebaseFirestoreException) {
        Sending.Failed(failure.problem)
    }

    /**
     * Tells everyone who is still waiting that they weren't picked. They stay in the draw, so [text] should
     * say that there could be another round. Never that there will be, because that's up to the organizer.
     */
    suspend fun tellNotChosen(eventId: String, text: String): Sending =
        tellAll(eventId, AlertKind.NOT_CHOSEN, Audience.WAITING, listOf(EntryStatus.WAITING), text)

    private suspend fun tellAll(
        eventId: String,
        kind: AlertKind,
        audience: Audience,
        statuses: List<EntryStatus>,
        text: String,
    ): Sending = try {
        // From the server, because the list saved on the phone can miss people.
        val people = database.entries(eventId)
            .whereIn("status", statuses)
            .get(Source.SERVER)
            .await()
            .toObjects<Entry>()
            .map { it.userId }
        tell(people, eventId, kind, audience, text)
    } catch (failure: FirebaseFirestoreException) {
        Sending.Failed(failure.problem)
    }

    private suspend fun tell(
        people: List<String>,
        eventId: String,
        kind: AlertKind,
        audience: Audience,
        text: String,
    ): Sending {
        if (people.isEmpty()) return Sending.NobodyThere
        val sender = account.userId.first()
        val event = database.events.document(eventId).get(Source.SERVER).await().toObject<Event>()
        val profile = database.users.document(sender).get(Source.SERVER).await().toObject<Profile>()
        if (event == null || profile == null) return Sending.Failed(Problem.SomethingElse)

        val line = AlertLogLine(
            eventId = eventId,
            eventName = event.name,
            senderId = sender,
            senderName = profile.name,
            kind = kind,
            audience = audience,
            text = text.trim(),
            recipients = people.size,
        )
        return deliver(line, people)
    }

    private suspend fun deliver(line: AlertLogLine, people: List<String>): Sending {
        val place = database.alertLog.document()
        return deliver(line.asAlert(place.id), people, savingLine = place.set(line))
    }

    /** For a message whose line in the log was already saved, together with whatever the message is about. */
    internal suspend fun deliver(alert: Alert, people: List<String>): Sending =
        if (people.isEmpty()) Sending.NobodyThere else deliver(alert, people, savingLine = Tasks.forResult(null))

    private suspend fun deliver(alert: Alert, people: List<String>, savingLine: Task<Void?>): Sending {
        val groups = people.chunked(PEOPLE_AT_ONCE)

        // Everything goes into Firestore's queue on the phone before we wait for any of it. That way a
        // lost connection or a closed app only delays the message.
        val savingAlerts = groups.map { save(alert, it) }

        val reached = withTimeoutOrNull(patience) {
            savingLine.await()
            groups.zip(savingAlerts).sumOf { (group, saving) -> peopleReached(alert, group, saving) }
        }
        return when (reached) {
            null -> Sending.OnItsWay(people.size)
            0 -> Sending.NobodyThere
            else -> Sending.Sent(reached)
        }
    }

    private fun save(alert: Alert, people: List<String>): Task<Void> {
        val batch = database.firestore.batch()
        // Everyone's copy has the log line's ID, so nobody can get the same message twice.
        people.forEach { batch.set(database.alerts(it).document(alert.logId), alert) }
        return batch.commit()
    }

    private suspend fun peopleReached(alert: Alert, group: List<String>, saving: Task<Void>): Int = try {
        saving.await()
        group.size
    } catch (refusal: FirebaseFirestoreException) {
        if (refusal.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw refusal
        // The rules refuse the whole group when one person in it has just left the draw. The others
        // should still hear, so they get theirs one at a time.
        if (group.size == 1) 0 else group.sumOf { peopleReached(alert, listOf(it), save(alert, listOf(it))) }
    }

    private companion object {
        /** The rules look up every person, and can only do 20 lookups for one save. */
        const val PEOPLE_AT_ONCE = 15
    }
}

/** What each person gets. The rules only let it through when it says the same as its line in the log. */
internal fun AlertLogLine.asAlert(logId: String) =
    Alert(kind = kind, eventId = eventId, eventName = eventName, text = text, logId = logId)
