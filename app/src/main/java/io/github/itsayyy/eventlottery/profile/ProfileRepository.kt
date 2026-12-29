package io.github.itsayyy.eventlottery.profile

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.alerts.Sending
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.contacts
import io.github.itsayyy.eventlottery.data.isOver
import io.github.itsayyy.eventlottery.draw.tryAgainWhenRefused
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.HandoverPlan
import io.github.itsayyy.eventlottery.organizing.HandoverRepository
import io.github.itsayyy.eventlottery.organizing.HandoverStart
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.organizing.TakeDownRepository
import java.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** What happens to an event when its owner deletes their profile. */
sealed interface EventPlan {
    /** Everyone who joined hears [text]. */
    data class TakeDown(val text: String) : EventPlan

    /** The asking goes on without the owner. If everyone says no, the event comes down. */
    data class HandOver(val to: HandoverPlan) : EventPlan
}

/** An event to choose an [EventPlan] for. Without [coOrganizers] it can only be taken down. */
data class OwnEvent(val event: Event, val coOrganizers: List<Person>)

sealed interface OwnEvents {
    data class Found(val events: List<OwnEvent>) : OwnEvents

    data class Failed(val why: Problem) : OwnEvents
}

/** What the person using this phone told the app about themselves. */
class ProfileRepository(
    private val database: Database,
    private val account: PhoneAccount,
    private val drafts: DraftStore,
    private val clock: Clock = Clock.systemUTC(),
    private val patience: Duration = 10.seconds,
) {
    private val handovers = HandoverRepository(database, account, clock)
    private val takeDowns = TakeDownRepository(database, account)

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

    /** The events that need a plan before this person can delete their profile. The ones that are over don't. */
    suspend fun eventsToDecide(): OwnEvents = try {
        val events = eventsToDecide(account.userId.first())
        OwnEvents.Found(events.map { OwnEvent(it, handovers.coOrganizers(it)) })
    } catch (failure: FirebaseFirestoreException) {
        OwnEvents.Failed(failure.problem)
    }

    /**
     * Deletes their profile and everything else about them. [plans] says what happens to each of the
     * [eventsToDecide], by event ID. [proof] is only needed when they have an account.
     *
     * If the connection drops halfway, trying again deletes the rest.
     */
    suspend fun delete(proof: Proof? = null, plans: Map<String, EventPlan> = emptyMap()): AccountResult =
        account.delete(proof) { me ->
            try {
                carryOut(plans, me).then {
                    PersonRemover(database).remove(me, takesEventsDown = false)
                    drafts.forget(me)
                    AccountResult.Done
                }
            } catch (failure: FirebaseFirestoreException) {
                failure.problem.asAccountProblem()
            }
        }

    private suspend fun eventsToDecide(me: String): List<Event> =
        database.eventsOrganizedBy(me).get(Source.SERVER).await().toObjects<Event>()
            .filter { !it.removed && !it.isOver(clock.instant()) && it.belongsTo(me) }

    private suspend fun carryOut(plans: Map<String, EventPlan>, me: String): AccountResult {
        val events = eventsToDecide(me).map { it.id }
        val undecided = events.toSet() - plans.keys
        if (undecided.isNotEmpty()) return AccountResult.EventsNeedPlans(undecided)
        events.forEach { eventId ->
            val result = carryOut(eventId, plans.getValue(eventId))
            if (result != AccountResult.Done) return result
        }
        // The last alerts can still be on this phone. Once the account is gone, nobody may send them.
        val isAllSent = withTimeoutOrNull(patience) {
            database.firestore.waitForPendingWrites().await()
            true
        }
        return if (isAllSent == true) AccountResult.Done else AccountResult.Problem.NoConnection
    }

    private suspend fun carryOut(eventId: String, plan: EventPlan): AccountResult = when (plan) {
        is EventPlan.TakeDown -> when (val told = takeDowns.takeDown(eventId, plan.text)) {
            is Sending.Failed -> told.why.asAccountProblem()
            else -> AccountResult.Done
        }
        is EventPlan.HandOver -> when (handovers.startAndLeave(eventId, plan.to)) {
            HandoverStart.Asking, HandoverStart.NoEvent -> AccountResult.Done
            // Someone stopped helping, or too much time went by while they were choosing.
            HandoverStart.DoesNotFit, HandoverStart.NotCoOrganizers -> AccountResult.EventsNeedPlans(setOf(eventId))
            HandoverStart.NoConnection -> AccountResult.Problem.NoConnection
            HandoverStart.SomethingElse -> AccountResult.Problem.SomethingElse
        }
    }

    private fun Problem.asAccountProblem() =
        if (this == Problem.NoConnection) AccountResult.Problem.NoConnection else AccountResult.Problem.SomethingElse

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
