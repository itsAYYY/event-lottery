package io.github.itsayyy.eventlottery.profile

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.contacts
import io.github.itsayyy.eventlottery.draw.tryAgainWhenRefused
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.organizing.DraftStore
import java.time.Clock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await

/**
 * Moves everything a phone did without an account to the account someone is logging in to.
 *
 * It needs the database twice, because both have to agree: once as the phone, and once as the account. The
 * phone keeps its own ID until everything has moved. If the connection drops halfway, logging in again moves
 * the rest. doc/database.md explains the rules.
 */
class AccountMove(
    private val asPhone: Database,
    private val asAccount: Database,
    private val drafts: DraftStore,
    private val clock: Clock = Clock.systemUTC(),
) {
    /**
     * Moves nothing and returns [AccountResult.Moves] when there's something that [agreedTo] doesn't mention.
     * Returns [AccountResult.Done] once nothing is left on the phone.
     */
    suspend fun run(phoneId: String, accountId: String, agreedTo: Moving?): AccountResult = try {
        // Names can be drawn at any moment. Then the rules refuse what's no longer true, and the next try
        // looks again. If that means losing a spot they didn't know about, it asks.
        tryAgainWhenRefused {
            val things = find(phoneId, accountId)
            val moving = things.moving(clock.instant())
            when {
                moving == Moving() -> AccountResult.Done
                agreedTo == null || !moving.isCoveredBy(agreedTo) -> AccountResult.Moves(moving)
                else -> AccountResult.Done.also { move(things) }
            }
        }
    } catch (failure: FirebaseFirestoreException) {
        if (failure.problem == Problem.NoConnection) AccountResult.Problem.NoConnection else AccountResult.Problem.SomethingElse
    }

    private suspend fun find(phoneId: String, accountId: String): FoundThings {
        val entries = asPhone.entriesOf(phoneId).fromServer().toObjects<Entry>().associateBy { it.eventId }
        val organizes = asPhone.eventsOrganizedBy(phoneId).fromServer().toObjects<Event>().associateBy { it.id }
        val invites = asPhone.invitesOf(phoneId).fromServer().toObjects<Invite>().associateBy { it.eventId }
        return FoundThings(
            phoneId = phoneId,
            accountId = accountId,
            profile = asPhone.profileOf(phoneId),
            accountProfile = asAccount.profileOf(accountId),
            entries = entries,
            accountEntries = asAccount.entriesOf(accountId).fromServer().toObjects<Entry>().associateBy { it.eventId },
            events = organizes + eventsCalled(entries.keys + invites.keys - organizes.keys),
            invites = invites,
            accountInvites = asAccount.invitesOf(accountId).fromServer().toObjects<Invite>().associateBy { it.eventId },
            alerts = asPhone.alerts(phoneId).fromServer().toObjects<Alert>(),
            comments = asPhone.commentsBy(phoneId).fromServer().size(),
            hasDraft = drafts.read(phoneId) != null,
        )
    }

    /** The phone reads these, because the account may not be allowed to see a private event yet. */
    private suspend fun eventsCalled(ids: Set<String>): Map<String, Event> = coroutineScope {
        ids.map { id -> async { asPhone.events.document(id).get(Source.SERVER).await().toObject<Event>() } }
            .awaitAll().filterNotNull().associateBy { it.id }
    }

    private suspend fun move(things: FoundThings) {
        agree(things)
        val profile = profileFor(things)
        things.eventMoves().forEach { moveEvent(it, things, profile) }
        moveInvites(things)
        moveAlerts(things)
        moveComments(things, profile)
        moveDraft(things)
        cleanUp(things)
    }

    private suspend fun agree(things: FoundThings) {
        val now = FieldValue.serverTimestamp()
        asPhone.save { set(asPhone.moves.document(things.phoneId), mapOf("to" to things.accountId, "agreedAt" to now)) }
        asAccount.save { set(asAccount.moves.document(things.accountId), mapOf("from" to things.phoneId, "agreedAt" to now)) }
    }

    /** The account keeps its own name and email. If it never had a profile, it gets the phone's. */
    private suspend fun profileFor(things: FoundThings): Profile {
        things.accountProfile?.let { return it }
        val phones = things.profile ?: return Profile()
        asAccount.save { putProfile(asAccount, things.accountId, before = null, phones) }
        return phones
    }

    private suspend fun moveEvent(move: EventMove, things: FoundThings, profile: Profile) {
        val organizers = if (move.phoneOrganizes) organizersOf(move.event, things, profile) else emptyMap()
        val newPlaces = if (move.phoneOrganizes) placesInHandover(move.event, things) else null
        asAccount.save {
            moveEntry(move, things, profile)
            val changes = organizers.toMutableMap()
            move.dropped?.status?.countedIn?.let { changes[it] = FieldValue.increment(-1) }
            if (changes.isNotEmpty()) update(asAccount.events.document(move.event.id), changes)
            if (newPlaces != null) update(asAccount.handovers.document(move.event.id), "people", newPlaces)
        }
    }

    /**
     * Who is asked to take over the event, with the account in the phone's place. Null when nothing has to change,
     * also when the account is on the list too. Then the phone's place is skipped, and the account keeps its own.
     */
    private suspend fun placesInHandover(event: Event, things: FoundThings): List<String>? {
        if (event.ownerId == things.phoneId || event.ownerId == things.accountId) return null
        val people = try {
            asAccount.handovers.document(event.id).get(Source.SERVER).await().toObject<Handover>()?.people.orEmpty()
        } catch (failure: FirebaseFirestoreException) {
            // The rules only show it when the phone is on the list.
            if (failure.problem == Problem.NotAllowed) return null else throw failure
        }
        if (things.phoneId !in people || things.accountId in people) return null
        return people.map { if (it == things.phoneId) things.accountId else it }
    }

    private fun Transaction.moveEntry(move: EventMove, things: FoundThings, profile: Profile) {
        val phonesPlace = asAccount.entry(move.event.id, things.phoneId)
        val accountsPlace = asAccount.entry(move.event.id, things.accountId)
        if (move.phones != null) delete(phonesPlace)
        when (move.stays) {
            // Everything else stays the same, so a spot keeps the time it had left.
            Stays.Phones -> set(
                accountsPlace,
                checkNotNull(move.phones).copy(userId = things.accountId, name = profile.name, email = profile.email),
            )
            Stays.Accounts -> Unit
            Stays.Neither -> if (move.accounts != null) delete(accountsPlace)
        }
    }

    /** The owner is always first, and nobody is on it twice. The rules expect exactly this order. */
    private fun organizersOf(event: Event, things: FoundThings, profile: Profile): Map<String, Any> {
        val others = event.organizerIds - things.phoneId
        return when {
            event.ownerId == things.phoneId -> mapOf(
                "ownerId" to things.accountId,
                "ownerName" to profile.name,
                "organizerIds" to listOf(things.accountId) + (others - things.accountId),
            )
            things.accountId in others -> mapOf("organizerIds" to others)
            else -> mapOf("organizerIds" to others + things.accountId)
        }
    }

    private suspend fun moveInvites(things: FoundThings) {
        val moving = things.movingInvites()
        things.invites.values.forEach { invite ->
            asAccount.save {
                delete(asAccount.invite(invite.eventId, things.phoneId))
                if (invite in moving) {
                    set(asAccount.invite(invite.eventId, things.accountId), invite.copy(userId = things.accountId))
                }
            }
        }
    }

    private suspend fun moveAlerts(things: FoundThings) {
        // Both heard the same thing when both were in one draw. Those have the same ID, and one is enough.
        val known = asAccount.alerts(things.accountId).fromServer().map { it.id }.toSet()
        things.alerts.chunked(ALERTS_AT_ONCE).forEach { alerts ->
            asAccount.save {
                alerts.forEach { alert ->
                    delete(asAccount.alerts(things.phoneId).document(alert.id))
                    if (alert.id !in known) set(asAccount.alerts(things.accountId).document(alert.id), alert)
                }
            }
        }
    }

    private suspend fun moveComments(things: FoundThings, profile: Profile) {
        val places = asPhone.commentsBy(things.phoneId).fromServer().map { asAccount.firestore.document(it.reference.path) }
        places.chunked(COMMENTS_AT_ONCE).forEach { comments ->
            asAccount.save {
                comments.forEach { update(it, mapOf("authorId" to things.accountId, "authorName" to profile.name)) }
            }
        }
    }

    /** An unfinished event is only saved on the phone. If the account left one here too, that one stays. */
    private suspend fun moveDraft(things: FoundThings) {
        val draft = drafts.read(things.phoneId) ?: return
        if (drafts.read(things.accountId) == null) drafts.keep(things.accountId, draft)
        drafts.forget(things.phoneId)
    }

    private suspend fun cleanUp(things: FoundThings) {
        asAccount.save { delete(asAccount.moves.document(things.accountId)) }
        asPhone.save {
            things.profile?.contacts()?.forEach { delete(asPhone.peopleWith(it).document(things.phoneId)) }
            delete(asPhone.users.document(things.phoneId))
            delete(asPhone.moves.document(things.phoneId))
        }
    }

    private suspend fun Query.fromServer() = get(Source.SERVER).await()

    private suspend fun Database.profileOf(userId: String) =
        users.document(userId).get(Source.SERVER).await().toObject<Profile>()

    /** A transaction fails without a connection. A batch would wait for it, and never say so. */
    private suspend fun Database.save(change: Transaction.() -> Unit) {
        firestore.runTransaction { it.change() }.await()
    }

    private companion object {
        /** The rules look up every alert, and can only do 20 lookups for one save. */
        const val ALERTS_AT_ONCE = 15
        const val COMMENTS_AT_ONCE = 400
    }
}
