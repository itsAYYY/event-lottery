package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.Query
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest

class CommentRepository(private val database: Database, private val account: PhoneAccount) {
    /** Follows the comments on an event, newest first, so new ones show up by themselves. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun commentsOn(eventId: String): Flow<Live<List<Comment>>> = account.userId.flatMapLatest {
        database.comments(eventId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .live { found -> found.toObjects<Comment>() }
    }

    /** Get one when someone starts typing, and keep it until [post] works. */
    fun newCommentId(eventId: String): String = database.comments(eventId).document().id

    /** Posts what someone typed. Trying again with the same [commentId] never posts it twice. */
    suspend fun post(eventId: String, commentId: String, typed: String): Saving {
        val me = account.userId.first()
        val newComment = database.comments(eventId).document(commentId)
        return database.saveOnline { transaction ->
            val profile = transaction.get(database.users.document(me)).toObject<Profile>()
            val event = transaction.get(database.events.document(eventId)).toObject<Event>()
            when {
                profile == null -> Saving.Failed(Saving.Reason.NoProfile)
                event == null || event.removed -> Saving.Failed(Saving.Reason.EventChanged)
                transaction.get(newComment).exists() -> Saving.Done
                else -> {
                    val comment = Comment(
                        authorId = me,
                        authorName = profile.name,
                        text = typed.trim(),
                        byOrganizer = me in event.organizerIds,
                    )
                    transaction.set(newComment, comment)
                    Saving.Done
                }
            }
        }
    }

    /** Deletes a comment for everyone. [canBeDeletedBy] says who may do that. */
    suspend fun delete(eventId: String, commentId: String): Saving = database.saveOnline { transaction ->
        transaction.delete(database.comments(eventId).document(commentId))
        Saving.Done
    }
}
