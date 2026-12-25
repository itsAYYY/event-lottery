package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.Query
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

class CommentRepository(private val database: Database, private val account: PhoneAccount) {
    /** Follows the comments on an event, newest first, so new ones show up by themselves. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun commentsOn(eventId: String): Flow<Live<List<Comment>>> = account.userId.flatMapLatest {
        database.comments(eventId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .live { found -> found.toObjects<Comment>() }
    }
}
