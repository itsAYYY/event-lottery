package io.github.itsayyy.eventlottery.admin

import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

/** What admins look through and take down. The database rules refuse all of it for anyone else. */
@OptIn(ExperimentalCoroutinesApi::class)
class AdminRepository(private val database: Database, private val account: PhoneAccount) {
    /** Whether to show the admin screens. Everything else in the app is the same for admins as for everyone. */
    fun isAdmin(): Flow<Live<Boolean>> =
        account.userId.flatMapLatest { userId -> database.admins.document(userId).live { it.exists() } }

    /** Every event, also private and removed ones, with the newest first. Ask for more when they scroll down. */
    fun events(atMost: Int): Flow<Live<List<Event>>> =
        follow(database.events.orderBy("createdAt", Query.Direction.DESCENDING), atMost) { it.toObjects<Event>() }

    /** Starts over when someone else logs in on this phone, because they may not be an admin. */
    private fun <T> follow(query: Query, atMost: Int, read: (QuerySnapshot) -> T): Flow<Live<T>> =
        account.userId.flatMapLatest { query.limit(atMost.toLong()).live(read) }
}
