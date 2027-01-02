package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.cleanEmail
import io.github.itsayyy.eventlottery.data.cleanPhone

/** What someone typed about themselves. Only the phone number can stay empty. */
data class Details(val name: String, val email: String, val phone: String = "")

enum class DetailProblem { NameMissing, NameTooLong, EmailInvalid, PhoneInvalid }

/** Everything that has to be fixed before [ProfileRepository.save]. The database checks the same things. */
fun Details.problems(): Set<DetailProblem> {
    val saved = asProfile()
    return buildSet {
        if (saved.name.isEmpty()) add(DetailProblem.NameMissing)
        if (saved.name.length > LONGEST_NAME) add(DetailProblem.NameTooLong)
        if (!canBeEmail(email)) add(DetailProblem.EmailInvalid)
        // Something without a single digit would otherwise be saved as "no phone number".
        if (phone.isNotBlank() && saved.phone?.let(PHONE::matches) != true) add(DetailProblem.PhoneInvalid)
    }
}

/** The way it's saved: no spaces around it, and one spelling for each email and phone number. */
internal fun Details.asProfile() = Profile(name.trim(), cleanEmail(email), cleanPhone(phone))

private const val LONGEST_NAME = 80
private const val LONGEST_EMAIL = 254

/** Only catches typing mistakes. Whether an address works shows when something is sent to it. */
internal fun canBeEmail(typed: String): Boolean = cleanEmail(typed).let { it.length <= LONGEST_EMAIL && EMAIL.matches(it) }

private val EMAIL = Regex("[^@ ]+@[^@ ]+[.][^@ ]+")

/** The longest number in the world has 15 digits. */
private val PHONE = Regex("[+]?[0-9]{7,15}")
