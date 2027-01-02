package io.github.itsayyy.eventlottery.alerts

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.organizing.saveOnline
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await

/** Someone an organizer can invite. */
data class Person(val userId: String, val name: String)

sealed interface PeopleSearch {
    /** Empty when nobody has exactly that name, email or phone. */
    data class Found(val people: List<Person>) : PeopleSearch

    data class Failed(val why: Problem) : PeopleSearch
}

/** How inviting someone went. Everything except [Invited] left things as they were. */
enum class InviteResult {
    Invited,

    /** They have an invite and haven't answered it yet. */
    AlreadyInvited,
    AlreadyInDraw,

    /** They run the event, so they can't be in its draw. */
    AlreadyOrganizer,

    /** Joining has closed, so they couldn't use the invite. */
    Closed,

    /** It's a public event, which people join without an invite. */
    NotPrivate,

    /** An event can have ten organizers, with its owner. */
    TooManyOrganizers,

    /** It never existed, or it was removed. */
    NoEvent,

    /** They don't organize this event. For inviting a co-organizer, they aren't its owner. */
    NotAllowed,
    NoConnection,
    SomethingElse,
}

/** Finds people and invites them to an event, for its organizers. */
class InviteRepository(
    private val database: Database,
    private val account: PhoneAccount,
    private val clock: Clock = Clock.systemUTC(),
) {
    /**
     * Finds the people whose whole name, email or phone is [typed]. Part of one never finds anyone, so nobody
     * can use this to look through everyone's details. Several people can share a name.
     */
    suspend fun findPeople(typed: String): PeopleSearch = try {
        val people = contactsMatching(typed).flatMap { contact ->
            database.peopleWith(contact).get(Source.SERVER).await().map { Person(it.id, it.getString("name").orEmpty()) }
        }
        PeopleSearch.Found(people.distinctBy(Person::userId))
    } catch (failure: FirebaseFirestoreException) {
        PeopleSearch.Failed(failure.problem)
    }

    /** Everyone an event's organizers invited or asked to help, answered or not, with the newest first. */
    fun invitesTo(eventId: String): Flow<Live<List<Invite>>> =
        database.invites(eventId).orderBy("invitedAt", Query.Direction.DESCENDING).live { it.toObjects<Invite>() }

    /**
     * Invites someone to the waiting list of a private event, and tells them with [text]. Both are saved at
     * once, so nobody has an invite they never heard about. Someone who said no can be asked again.
     */
    suspend fun inviteToWaitingList(eventId: String, person: Person, text: String): InviteResult =
        invite(eventId, person, InviteKind.WAITING_LIST, text)

    /**
     * Asks someone to help run an event, and tells them with [text]. Only the event's owner can. It also works
     * for someone in the draw, who leaves it when they say yes, and it replaces an invite to the waiting list
     * that they haven't answered.
     */
    suspend fun inviteCoOrganizer(eventId: String, person: Person, text: String): InviteResult =
        invite(eventId, person, InviteKind.CO_ORGANIZER, text)

    /**
     * Takes back a question to help run an event, as long as they haven't said yes. They can't answer it after
     * this. Fails with [Saving.Reason.EventChanged] when they just became a co-organizer.
     */
    suspend fun takeBack(eventId: String, person: Person): Saving = database.saveOnline { transaction ->
        val invitePlace = database.invite(eventId, person.userId)
        when (transaction.get(invitePlace).toObject<Invite>()?.status) {
            InviteStatus.ACCEPTED -> return@saveOnline Saving.Failed(Saving.Reason.EventChanged)
            InviteStatus.PENDING -> transaction.delete(invitePlace)
            InviteStatus.DECLINED, null -> Unit
        }
        Saving.Done
    }

    /**
     * Takes someone off the co-organizers, and tells them with [text]. Only the event's owner can. Their old invite
     * stays, because without it they couldn't get this alert. It doesn't let them do anything.
     */
    suspend fun removeCoOrganizer(eventId: String, person: Person, text: String): Saving {
        val me = account.userId.first()
        return database.saveOnline { transaction ->
            val eventPlace = database.events.document(eventId)
            val event = transaction.get(eventPlace).toObject<Event>()
            val profile = transaction.get(database.users.document(me)).toObject<Profile>()
            val hasInvite = transaction.get(database.invite(eventId, person.userId)).exists()
            if (event == null || event.removed) return@saveOnline Saving.Failed(Saving.Reason.EventChanged)
            // They stopped by themselves in the meantime.
            if (person.userId !in event.organizerIds) return@saveOnline Saving.Done

            transaction.update(eventPlace, "organizerIds", FieldValue.arrayRemove(person.userId))
            if (profile != null && hasInvite) {
                val line = AlertLogLine(
                    eventId = eventId,
                    eventName = event.name,
                    senderId = me,
                    senderName = profile.name,
                    kind = AlertKind.MESSAGE,
                    audience = Audience.CO_ORGANIZERS,
                    text = text.trim(),
                    recipients = 1,
                )
                val place = database.alertLog.document()
                transaction.set(place, line)
                transaction.set(database.alerts(person.userId).document(place.id), line.asAlert(place.id))
            }
            Saving.Done
        }
    }

    private suspend fun invite(eventId: String, person: Person, kind: InviteKind, text: String): InviteResult {
        val organizer = account.userId.first()
        return try {
            database.firestore.runTransaction { it.invite(eventId, person, kind, organizer, text) }.await()
        } catch (failure: FirebaseFirestoreException) {
            when (failure.problem) {
                Problem.NoConnection -> InviteResult.NoConnection
                Problem.NotAllowed -> InviteResult.NotAllowed
                Problem.SomethingElse -> InviteResult.SomethingElse
            }
        }
    }

    private fun Transaction.invite(
        eventId: String,
        person: Person,
        kind: InviteKind,
        organizer: String,
        text: String,
    ): InviteResult {
        val invitePlace = database.invite(eventId, person.userId)
        val event = get(database.events.document(eventId)).toObject<Event>() ?: return InviteResult.NoEvent
        whyNot(event, person, kind, organizer)?.let { return it }
        val isInDraw = get(database.entry(eventId, person.userId)).exists()
        if (kind == InviteKind.WAITING_LIST && isInDraw) return InviteResult.AlreadyInDraw
        val earlier = get(invitePlace).toObject<Invite>()
        // The other way around, a co-organizer could replace what the owner asked.
        val canReplace = earlier?.kind == InviteKind.WAITING_LIST && kind == InviteKind.CO_ORGANIZER
        if (earlier?.status == InviteStatus.PENDING && !canReplace) return InviteResult.AlreadyInvited
        val profile = get(database.users.document(organizer)).toObject<Profile>() ?: return InviteResult.SomethingElse

        val invite = Invite(
            userId = person.userId,
            eventId = eventId,
            eventName = event.name,
            name = person.name,
            kind = kind,
            invitedBy = organizer,
        )
        set(invitePlace, invite)
        tell(invite, senderName = profile.name, text)
        return InviteResult.Invited
    }

    private fun Transaction.tell(invite: Invite, senderName: String, text: String) {
        val line = AlertLogLine(
            eventId = invite.eventId,
            eventName = invite.eventName,
            senderId = invite.invitedBy,
            senderName = senderName,
            kind = when (invite.kind) {
                InviteKind.WAITING_LIST -> AlertKind.WAITING_LIST_INVITE
                InviteKind.CO_ORGANIZER -> AlertKind.CO_ORGANIZER_INVITE
            },
            audience = Audience.INVITED,
            text = text.trim(),
            recipients = 1,
        )
        val place = database.alertLog.document()
        set(place, line)
        set(database.alerts(invite.userId).document(place.id), line.asAlert(place.id))
    }

    private fun whyNot(event: Event, person: Person, kind: InviteKind, organizer: String): InviteResult? = when {
        event.removed -> InviteResult.NoEvent
        person.userId in event.organizerIds -> InviteResult.AlreadyOrganizer
        else -> when (kind) {
            InviteKind.WAITING_LIST -> when {
                !event.inviteOnly -> InviteResult.NotPrivate
                event.registrationAt(clock.instant()) == Registration.Closed -> InviteResult.Closed
                else -> null
            }
            InviteKind.CO_ORGANIZER -> when {
                organizer != event.ownerId -> InviteResult.NotAllowed
                event.organizerIds.size >= MOST_ORGANIZERS -> InviteResult.TooManyOrganizers
                else -> null
            }
        }
    }
}

/** With the owner. The rules stop at ten as well. */
internal const val MOST_ORGANIZERS = 10
