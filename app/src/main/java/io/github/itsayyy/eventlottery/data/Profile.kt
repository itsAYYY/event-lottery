package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import java.util.Locale

/** What someone told the app about themselves, saved in `users/{person}`. */
data class Profile(
    val name: String = "",
    /** Always in lower case. [cleanEmail] takes care of that. */
    val email: String = "",
    val phone: String? = null,
    val wantsNotifications: Boolean = true,
    val createdAt: Timestamp? = null,
)

/** The same address has one spelling everywhere, however it was typed. */
fun cleanEmail(typed: String): String = typed.trim().lowercase(Locale.ROOT)

/** Keeps the digits, and the plus in front of a country code. Null when nothing was typed. */
fun cleanPhone(typed: String): String? {
    val digits = typed.filter(Char::isDigit)
    return when {
        digits.isEmpty() -> null
        typed.trim().startsWith("+") -> "+$digits"
        else -> digits
    }
}

/**
 * Where organizers can find this person, in `contacts/{contact}/people/{person}`. Whenever a profile
 * is saved, these are saved with it, and the old ones are deleted.
 */
fun Profile.contacts(): List<String> = listOfNotNull(
    "name:${name.lowercase(Locale.ROOT)}",
    "email:$email",
    phone?.let { "phone:$it" },
    // A slash would split a name or email into two folders, so one with a slash can only be found another way.
).filterNot { '/' in it }
