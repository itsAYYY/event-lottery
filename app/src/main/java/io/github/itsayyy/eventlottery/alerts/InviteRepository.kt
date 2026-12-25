package io.github.itsayyy.eventlottery.alerts

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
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
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import java.time.Clock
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

    /** It never existed, or it was removed. */
    NoEvent,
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

    /**
     * Invites someone to the waiting list of a private event, and tells them with [text]. Both are saved at
     * once, so nobody has an invite they never heard about. Someone who said no can be asked again.
     */
    suspend fun inviteToWaitingList(eventId: String, person: Person, text: String): InviteResult {
        val organizer = account.userId.first()
        return try {
            database.firestore.runTransaction { it.invite(eventId, person, organizer, text) }.await()
        } catch (failure: FirebaseFirestoreException) {
            when (failure.problem) {
                Problem.NoConnection -> InviteResult.NoConnection
                Problem.NotAllowed -> InviteResult.NotAllowed
                Problem.SomethingElse -> InviteResult.SomethingElse
            }
        }
    }

    private fun Transaction.invite(eventId: String, person: Person, organizer: String, text: String): InviteResult {
        val invitePlace = database.invite(eventId, person.userId)
        val event = get(database.events.document(eventId)).toObject<Event>() ?: return InviteResult.NoEvent
        whyNot(event, person)?.let { return it }
        if (get(database.entry(eventId, person.userId)).exists()) return InviteResult.AlreadyInDraw
        val earlier = get(invitePlace).toObject<Invite>()
        if (earlier?.status == InviteStatus.PENDING) return InviteResult.AlreadyInvited
        val profile = get(database.users.document(organizer)).toObject<Profile>() ?: return InviteResult.SomethingElse

        val invite = Invite(
            userId = person.userId,
            eventId = eventId,
            eventName = event.name,
            name = person.name,
            kind = InviteKind.WAITING_LIST,
            invitedBy = organizer,
        )
        set(invitePlace, invite)
        tell(invite, senderName = profile.name, AlertKind.WAITING_LIST_INVITE, text)
        return InviteResult.Invited
    }

    private fun Transaction.tell(invite: Invite, senderName: String, kind: AlertKind, text: String) {
        val line = AlertLogLine(
            eventId = invite.eventId,
            eventName = invite.eventName,
            senderId = invite.invitedBy,
            senderName = senderName,
            kind = kind,
            audience = Audience.INVITED,
            text = text.trim(),
            recipients = 1,
        )
        val place = database.alertLog.document()
        set(place, line)
        set(database.alerts(invite.userId).document(place.id), line.asAlert(place.id))
    }

    private fun whyNot(event: Event, person: Person): InviteResult? = when {
        event.removed -> InviteResult.NoEvent
        !event.inviteOnly -> InviteResult.NotPrivate
        person.userId in event.organizerIds -> InviteResult.AlreadyOrganizer
        event.registrationAt(clock.instant()) == Registration.Closed -> InviteResult.Closed
        else -> null
    }
}
