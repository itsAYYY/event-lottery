package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.data.cleanEmail
import io.github.itsayyy.eventlottery.data.cleanPhone
import java.util.Locale

/**
 * Every contact that [typed] could mean, spelled the way `Profile.contacts` saves them. An organizer types
 * a name, an email or a phone number into the same box, so this works out which ones it can be.
 */
internal fun contactsMatching(typed: String): List<String> {
    val text = typed.trim()
    if (text.isEmpty()) return emptyList()
    return buildList {
        add("name:${text.lowercase(Locale.ROOT)}")
        if ('@' in text) add("email:${cleanEmail(text)}")
        if (text.none(Char::isLetter)) cleanPhone(text)?.let { phone -> addAll(spellingsOf(phone).map { "phone:$it" }) }
    }.filterNot { '/' in it } // The database can't look up a name or email with a slash, and never saves one.
}

/**
 * One person saves +1 780 555 0100 and the organizer types 780 555 0100. It's the same number, so look for
 * it both ways.
 */
private fun spellingsOf(phone: String): List<String> {
    val local = NORTH_AMERICAN.matchEntire(phone)?.groupValues?.get(1)
    if (local != null) return listOf(local, "1$local", "+1$local")
    val digits = phone.removePrefix("+")
    return listOf(digits, "+$digits")
}

/** Ten digits, with or without the country code 1 in front. The ten never start with 0 or 1. */
private val NORTH_AMERICAN = Regex("(?:\\+?1)?([2-9]\\d{9})")
