package io.github.itsayyy.eventlottery.admin

import io.github.itsayyy.eventlottery.data.Database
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
}
