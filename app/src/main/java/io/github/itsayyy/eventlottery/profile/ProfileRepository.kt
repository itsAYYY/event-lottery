package io.github.itsayyy.eventlottery.profile

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.contacts
import io.github.itsayyy.eventlottery.draw.tryAgainWhenRefused
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.Saving
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.tasks.await

/** What the person using this phone told the app about themselves. */
class ProfileRepository(
    private val database: Database,
    private val account: PhoneAccount,
    private val drafts: DraftStore,
) {
    /** Null until they fill it in. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun myProfile(): Flow<Live<Profile?>> =
        account.userId.flatMapLatest { userId -> database.users.document(userId).live { it.toObject<Profile>() } }

    /**
     * Saves [details], which can't have any [problems]. Organizers can find them by the new ones right away,
     * and see the new name and email in their lists.
     */
    suspend fun save(details: Details): Saving {
        require(details.problems().isEmpty()) { "These details still have problems: ${details.problems()}" }
        val me = account.userId.first()
        return try {
            // Someone can leave a draw on another phone at the same moment. The next try finds the ones left.
            tryAgainWhenRefused { save(me, details.asProfile()) }
            Saving.Done
        } catch (failure: FirebaseFirestoreException) {
            val isOffline = failure.problem == Problem.NoConnection
            Saving.Failed(if (isOffline) Saving.Reason.NoConnection else Saving.Reason.SomethingElse)
        }
    }

    /**
     * Deletes their profile and everything else about them. The events they own are removed for everyone, so
     * warn them first. [proof] is only needed when they have an account.
     *
     * If the connection drops halfway, trying again deletes the rest.
     */
    suspend fun delete(proof: Proof? = null): AccountResult = account.delete(proof) { me ->
        try {
            PersonRemover(database).remove(me)
            drafts.forget(me)
            AccountResult.Done
        } catch (failure: FirebaseFirestoreException) {
            val isOffline = failure.problem == Problem.NoConnection
            if (isOffline) AccountResult.Problem.NoConnection else AccountResult.Problem.SomethingElse
        }
    }

    private suspend fun save(me: String, typed: Profile) {
        // A transaction can't search, so the lists come first. The ones on the phone can be old.
        val myEntries = database.entriesOf(me).get(Source.SERVER).await().map { it.reference }
        val myEvents = database.eventsOrganizedBy(me).get(Source.SERVER).await()
            .toObjects<Event>().filter { it.ownerId == me }.map { database.events.document(it.id) }
        database.firestore.runTransaction { transaction ->
            val before = transaction.get(database.users.document(me)).toObject<Profile>()
            transaction.putProfile(database, me, before, typed)
            if (before?.name != typed.name || before?.email != typed.email) {
                myEntries.forEach { transaction.update(it, mapOf("name" to typed.name, "email" to typed.email)) }
                myEvents.forEach { transaction.update(it, "ownerName", typed.name) }
            }
        }.await()
    }
}

/**
 * Saves [after] as this person's profile, and makes them findable by it. [before] is null when they had none.
 * The day it was created and the choice about notifications only change with a new profile.
 */
internal fun Transaction.putProfile(database: Database, userId: String, before: Profile?, after: Profile) {
    val place = database.users.document(userId)
    val fields = mapOf("name" to after.name, "email" to after.email, "phone" to after.phone)
    if (before == null) {
        set(place, fields + mapOf("wantsNotifications" to after.wantsNotifications, "createdAt" to FieldValue.serverTimestamp()))
    } else {
        update(place, fields)
    }
    val old = before?.contacts().orEmpty() - after.contacts().toSet()
    old.forEach { delete(database.peopleWith(it).document(userId)) }
    after.contacts().forEach { set(database.peopleWith(it).document(userId), mapOf("name" to after.name)) }
}
