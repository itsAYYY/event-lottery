package io.github.itsayyy.eventlottery.admin

import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.organizing.saveOnline
import io.github.itsayyy.eventlottery.profile.PersonRemover
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.belongsTo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.tasks.await

/** Someone with a profile. [userId] is the ID everything else about them is saved under. */
data class Member(val userId: String, val profile: Profile)

/** A comment, and the event it's on. */
data class PostedComment(val eventId: String, val comment: Comment)

/** Everything admins can look through. */
enum class AdminList { Events, People, Posters, Comments, Messages }

/** What admins look through and take down. The database rules refuse all of it for anyone else. */
@OptIn(ExperimentalCoroutinesApi::class)
class AdminRepository(private val database: Database, private val account: PhoneAccount) {
    /** Whether to show the admin screens. Everything else in the app is the same for admins as for everyone. */
    fun isAdmin(): Flow<Live<Boolean>> =
        account.userId.flatMapLatest { userId -> database.admins.document(userId).live { it.exists() } }

    /** Every event, also private and removed ones, with the newest first. Ask for more when they scroll down. */
    fun events(atMost: Int): Flow<Live<List<Event>>> =
        follow(everything(AdminList.Events), atMost) { it.toObjects<Event>() }

    /** Everyone with a profile, by name. */
    fun people(atMost: Int): Flow<Live<List<Member>>> =
        follow(everything(AdminList.People), atMost) { found ->
            found.documents.mapNotNull { person -> person.toObject<Profile>()?.let { Member(person.id, it) } }
        }

    /**
     * The events that have a poster, newest first. The pictures aren't in here, because they can be 700 KB
     * each. Get each one with [poster] when it comes into view.
     */
    fun eventsWithPosters(atMost: Int): Flow<Live<List<Event>>> =
        follow(everything(AdminList.Posters), atMost) { it.toObjects<Event>() }

    /** Null when it was removed a moment ago. */
    fun poster(eventId: String): Flow<Live<Poster?>> =
        account.userId.flatMapLatest { database.posters.document(eventId).live { it.toObject<Poster>() } }

    /** The comments on every event, newest first. */
    fun comments(atMost: Int): Flow<Live<List<PostedComment>>> = follow(everything(AdminList.Comments), atMost) { found ->
        found.documents.mapNotNull { document ->
            val eventId = document.reference.parent.parent?.id
            val comment = document.toObject<Comment>()
            if (eventId == null || comment == null) null else PostedComment(eventId, comment)
        }
    }

    /** Everything organizers sent, newest first. One line for each message, however many people got it. */
    fun messageLog(atMost: Int): Flow<Live<List<AlertLogLine>>> =
        follow(everything(AdminList.Messages), atMost) { it.toObjects<AlertLogLine>() }

    private fun everything(list: AdminList): Query = when (list) {
        AdminList.Events -> database.events.orderBy("createdAt", Query.Direction.DESCENDING)
        AdminList.People -> database.users.orderBy("name")
        AdminList.Posters -> database.events.whereEqualTo("hasPoster", true).orderBy("createdAt", Query.Direction.DESCENDING)
        AdminList.Comments -> database.allComments()
        AdminList.Messages -> database.alertLog.orderBy("sentAt", Query.Direction.DESCENDING)
    }

    /** How many are in a whole [list]. The server counts them, so nothing is loaded. Null when it can't say right now. */
    suspend fun howMany(list: AdminList): Int? = try {
        everything(list).count().get(AggregateSource.SERVER).await().count.toInt()
    } catch (_: FirebaseFirestoreException) {
        null
    }

    /** Null as long as it isn't here. */
    fun event(eventId: String): Flow<Live<Event?>> =
        account.userId.flatMapLatest { database.events.document(eventId).live { it.toObject<Event>() } }

    /** The events that come down together with this person. Null when the server can't say right now. */
    suspend fun eventsRunBy(userId: String): List<Event>? = try {
        database.eventsOrganizedBy(userId).get(Source.SERVER).await().toObjects<Event>().filter { !it.removed && it.belongsTo(userId) }
    } catch (_: FirebaseFirestoreException) {
        null
    }

    /** Takes an event down for good. The people who joined still see it, marked as removed. */
    suspend fun removeEvent(eventId: String): Saving = database.saveOnline { transaction ->
        transaction.update(database.events.document(eventId), "removed", true)
        Saving.Done
    }

    /**
     * Removes someone's profile and everything else about them, the same as when they delete it themselves.
     * The events they own are removed too, so warn the admin first. Trying again finishes what's left.
     *
     * Only the person can delete the account they log in with. They can still open the app, and start over
     * with a new profile.
     */
    suspend fun removePerson(userId: String): Saving = try {
        PersonRemover(database).remove(userId)
        Saving.Done
    } catch (failure: FirebaseFirestoreException) {
        val isOffline = failure.problem == Problem.NoConnection
        Saving.Failed(if (isOffline) Saving.Reason.NoConnection else Saving.Reason.SomethingElse)
    }

    /** Takes a poster down. The event goes on with a card that has none. */
    suspend fun removePoster(eventId: String): Saving = database.saveOnline { transaction ->
        transaction.delete(database.posters.document(eventId))
        transaction.update(database.events.document(eventId), "hasPoster", false)
        Saving.Done
    }

    suspend fun removeComment(posted: PostedComment): Saving = database.saveOnline { transaction ->
        transaction.delete(database.comments(posted.eventId).document(posted.comment.id))
        Saving.Done
    }

    /** Starts over when someone else logs in on this phone, because they may not be an admin. */
    private fun <T> follow(query: Query, atMost: Int, read: (QuerySnapshot) -> T): Flow<Live<T>> =
        account.userId.flatMapLatest { query.limit(atMost.toLong()).live(read) }
}
