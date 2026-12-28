package io.github.itsayyy.eventlottery.profile

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.contacts
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.organizing.saveOnline
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest

/** What the person using this phone told the app about themselves. */
class ProfileRepository(private val database: Database, private val account: PhoneAccount) {
    /** Null until they fill it in. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun myProfile(): Flow<Live<Profile?>> =
        account.userId.flatMapLatest { userId -> database.users.document(userId).live { it.toObject<Profile>() } }

    /** Saves [details], which can't have any [problems]. Organizers can find them by the new ones right away. */
    suspend fun save(details: Details): Saving {
        require(details.problems().isEmpty()) { "These details still have problems: ${details.problems()}" }
        val me = account.userId.first()
        val typed = details.asProfile()
        return database.saveOnline { transaction ->
            val place = database.users.document(me)
            val before = transaction.get(place).toObject<Profile>()
            val fields = mapOf("name" to typed.name, "email" to typed.email, "phone" to typed.phone)
            if (before == null) {
                val rest = mapOf("wantsNotifications" to true, "createdAt" to FieldValue.serverTimestamp())
                transaction.set(place, fields + rest)
            } else {
                transaction.update(place, fields)
            }
            transaction.replaceContacts(me, before, typed)
            Saving.Done
        }
    }

    private fun Transaction.replaceContacts(me: String, before: Profile?, after: Profile) {
        val old = before?.contacts().orEmpty() - after.contacts().toSet()
        old.forEach { delete(database.peopleWith(it).document(me)) }
        after.contacts().forEach { set(database.peopleWith(it).document(me), mapOf("name" to after.name)) }
    }
}
