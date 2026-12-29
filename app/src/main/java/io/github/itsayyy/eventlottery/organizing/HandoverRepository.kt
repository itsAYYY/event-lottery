package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.alerts.asAlert
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.Turn
import io.github.itsayyy.eventlottery.data.mostAnswerHours
import io.github.itsayyy.eventlottery.data.ownerLeft
import io.github.itsayyy.eventlottery.data.turnAt
import io.github.itsayyy.eventlottery.draw.tryAgainWhenRefused
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await

/** Who the owner wants to ask, in order, and how long each of them gets. */
data class HandoverPlan(
    /** One to three co-organizers. */
    val people: List<String>,
    /** From 1 up to [Event.mostAnswerHours][mostAnswerHours]. */
    val hoursEach: Int,
    /** What the alert says to whoever is asked. */
    val askText: String,
    /** What the alert says when everyone said no. It goes to the owner, or to everyone who joined if the owner left. */
    val refusedText: String,
)

/** How asking co-organizers to take over went. Everything except [Asking] left things as they were. */
enum class HandoverStart {
    Asking,

    /** The event starts before everyone would have had their time. */
    DoesNotFit,

    /** One of them stopped helping in the meantime. */
    NotCoOrganizers,

    /** It was removed. */
    NoEvent,
    NoConnection,
    SomethingElse,
}

/** How answering a handover went. */
enum class HandoverAnswer {
    NowOwner,
    SaidNo,

    /** Their time ran out, the owner cancelled, or the event started. */
    TooLate,

    /** The new owner's name goes on the event, so they need a profile. */
    NoProfile,
    NoConnection,
    SomethingElse,
}

/**
 * Hands an event over to one of its co-organizers. One is asked after the other, and [turnAt] says whose turn it
 * is. The rest of the work happens in [HandoverCheck], because nobody's phone has to be on when time runs out.
 */
class HandoverRepository(
    private val database: Database,
    private val account: PhoneAccount,
    private val clock: Clock = Clock.systemUTC(),
) {
    /** The co-organizers of [event] with their names, for its organizers. */
    suspend fun coOrganizers(event: Event): List<Person> = (event.organizerIds - event.ownerId).map { userId ->
        // Everyone who helps has an invite that they accepted. Profiles are private.
        val invite = database.invite(event.id, userId).get().await().toObject<Invite>()
        Person(userId, invite?.name.orEmpty())
    }

    /**
     * What the owner or whoever is asked right now can see. For everyone else it fails with
     * [Problem.NotAllowed], also when there is no handover, so co-organizers can't tell that they're on the list.
     * It doesn't change by itself when time runs out. [turnAt] does.
     */
    fun handover(eventId: String): Flow<Live<Handover?>> =
        database.handovers.document(eventId).live { it.toObject<Handover>() }

    /** Asks the first one, and tells them. If the owner was already asking, this starts over. */
    suspend fun start(eventId: String, plan: HandoverPlan): HandoverStart = start(eventId, plan, ownerLeaves = false)

    /**
     * For an owner who deletes their profile. They stop being an organizer in the same save, so the event is never
     * without someone who's asked.
     */
    internal suspend fun startAndLeave(eventId: String, plan: HandoverPlan): HandoverStart =
        start(eventId, plan, ownerLeaves = true)

    private suspend fun start(eventId: String, plan: HandoverPlan, ownerLeaves: Boolean): HandoverStart {
        require(plan.people.size in 1..MOST_PEOPLE) { "Asks ${plan.people.size} people" }
        require(plan.hoursEach >= 1) { "Gives them ${plan.hoursEach} hours" }
        val me = account.userId.first()
        val logId = database.alertLog.document().id
        return try {
            tryAgainWhenRefused {
                database.firestore.runTransaction { it.start(eventId, plan, me, logId, ownerLeaves) }.await()
            }
        } catch (failure: FirebaseFirestoreException) {
            if (failure.problem == Problem.NoConnection) HandoverStart.NoConnection else HandoverStart.SomethingElse
        }
    }

    private fun Transaction.start(
        eventId: String,
        plan: HandoverPlan,
        me: String,
        logId: String,
        ownerLeaves: Boolean,
    ): HandoverStart {
        val eventPlace = database.events.document(eventId)
        val event = get(eventPlace).toObject<Event>()
        val profile = get(database.users.document(me)).toObject<Profile>()
        when {
            event == null || event.removed -> return HandoverStart.NoEvent
            !(event.organizerIds - me).containsAll(plan.people) -> return HandoverStart.NotCoOrganizers
            plan.hoursEach > event.mostAnswerHours(plan.people.size, clock.instant()) -> return HandoverStart.DoesNotFit
            profile == null -> return HandoverStart.SomethingElse
        }

        val line = AlertLogLine(
            eventId = eventId,
            eventName = event.name,
            senderId = me,
            senderName = profile.name,
            kind = AlertKind.HANDOVER,
            audience = Audience.CO_ORGANIZERS,
            text = plan.askText.trim(),
            recipients = plan.people.size,
        )
        val handover = Handover(
            people = plan.people,
            answerHours = plan.hoursEach,
            askText = line.text,
            refusedText = plan.refusedText.trim(),
            logId = logId,
        )
        set(database.alertLog.document(logId), line)
        set(database.handovers.document(eventId), handover)
        set(database.alerts(plan.people.first()).document(logId), line.asAlert(logId))
        if (ownerLeaves) update(eventPlace, "organizerIds", FieldValue.arrayRemove(me))
        return HandoverStart.Asking
    }

    /** The owner changed their mind. Works until someone has accepted. */
    suspend fun cancel(eventId: String): Saving = database.saveOnline { transaction ->
        transaction.delete(database.handovers.document(eventId))
        Saving.Done
    }

    /** Says yes. This person becomes the owner, and the old one stays on as a co-organizer. */
    suspend fun accept(eventId: String): HandoverAnswer = answer(eventId) { me, event, _ ->
        val profile = get(database.users.document(me)).toObject<Profile>() ?: return@answer HandoverAnswer.NoProfile
        val newOwner = mapOf(
            "ownerId" to me,
            "ownerName" to profile.name,
            "organizerIds" to listOf(me) + (event.organizerIds - me),
        )
        update(database.events.document(eventId), newOwner)
        delete(database.handovers.document(eventId))
        if (!event.ownerLeft) set(database.invite(eventId, event.ownerId), event.inviteForOldOwner(newOwnerId = me))
        HandoverAnswer.NowOwner
    }

    /** Says no, which asks the next one right away. */
    suspend fun sayNo(eventId: String): HandoverAnswer {
        val answer = passOn(eventId)
        if (answer == HandoverAnswer.SaidNo) {
            try {
                // If that was the last one and the owner is gone, the event comes down now.
                HandoverCheck(database, account, clock = clock).lookAt(eventId)
            } catch (_: FirebaseFirestoreException) {
                // Their no was saved. The next check on any organizer's phone does the rest.
            }
        }
        return answer
    }

    private suspend fun passOn(eventId: String): HandoverAnswer = answer(eventId) { me, event, handover ->
        val next = handover.copy(turn = handover.people.indexOf(me) + 1, turnStartedAt = null)
        val changes = mapOf("turn" to next.turn, "turnStartedAt" to FieldValue.serverTimestamp())
        update(database.handovers.document(eventId), changes)
        when (val turn = next.turnAt(clock.instant(), event)) {
            is Turn.Of -> set(database.alerts(turn.userId).document(handover.logId), handover.askAlert(event))
            Turn.EveryoneSaidNo ->
                if (!event.ownerLeft) {
                    val alert = handover.refusedAlert(event)
                    set(database.alerts(event.ownerId).document(alert.id), alert)
                }
            Turn.Stopped -> Unit
        }
        HandoverAnswer.SaidNo
    }

    private suspend fun answer(
        eventId: String,
        answer: Transaction.(me: String, event: Event, handover: Handover) -> HandoverAnswer,
    ): HandoverAnswer {
        val me = account.userId.first()
        return try {
            tryAgainWhenRefused {
                database.firestore.runTransaction { transaction ->
                    val handover = transaction.get(database.handovers.document(eventId)).toObject<Handover>()
                    val event = transaction.get(database.events.document(eventId)).toObject<Event>()
                    // Whether it's still their turn is up to the rules. The time on this phone can be wrong.
                    if (handover == null || event == null || me !in handover.people) {
                        HandoverAnswer.TooLate
                    } else {
                        transaction.answer(me, event, handover)
                    }
                }.await()
            }
        } catch (failure: FirebaseFirestoreException) {
            when (failure.problem) {
                Problem.NoConnection -> HandoverAnswer.NoConnection
                // The rules refuse every answer from someone whose turn it isn't.
                Problem.NotAllowed -> HandoverAnswer.TooLate
                Problem.SomethingElse -> HandoverAnswer.SomethingElse
            }
        }
    }

    /** For co-organizers, also someone who used to be the owner. The owner has to hand the event over first. */
    suspend fun stopHelping(eventId: String): Saving {
        val me = account.userId.first()
        return database.saveOnline { transaction ->
            transaction.update(database.events.document(eventId), "organizerIds", FieldValue.arrayRemove(me))
            Saving.Done
        }
    }

    /** Like the other co-organizers have, because that's where the new owner gets their name from. */
    private fun Event.inviteForOldOwner(newOwnerId: String) = mapOf(
        "userId" to ownerId,
        "eventId" to id,
        "eventName" to name,
        "name" to ownerName,
        "kind" to InviteKind.CO_ORGANIZER,
        "status" to InviteStatus.ACCEPTED,
        "invitedBy" to newOwnerId,
        "invitedAt" to FieldValue.serverTimestamp(),
        "answeredAt" to FieldValue.serverTimestamp(),
        "code" to null,
    )

    companion object {
        const val MOST_PEOPLE = 3
    }
}

/** For whoever is asked right now. Its ID is the log line's, so nobody can get it twice. */
internal fun Handover.askAlert(event: Event) =
    Alert(id = logId, kind = AlertKind.HANDOVER, eventId = event.id, eventName = event.name, text = askText, logId = logId)

/** For the owner, when everyone said no. */
internal fun Handover.refusedAlert(event: Event) = Alert(
    id = "refused-$logId",
    kind = AlertKind.HANDOVER_REFUSED,
    eventId = event.id,
    eventName = event.name,
    text = refusedText,
    logId = logId,
)
