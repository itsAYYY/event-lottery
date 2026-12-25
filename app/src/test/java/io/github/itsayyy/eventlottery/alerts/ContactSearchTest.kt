package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.cleanPhone
import io.github.itsayyy.eventlottery.data.contacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactSearchTest {
    /** Whether typing [typed] finds this person, given how their profile is saved. */
    private fun Profile.isFoundBy(typed: String) = contactsMatching(typed).any { it in contacts() }

    private val ana = Profile("Ana Osei", "ana@example.com")

    private fun withPhone(typed: String) = ana.copy(phone = cleanPhone(typed))

    @Test
    fun aNameIsFoundHoweverItsCapitalsAreTyped() = assertTrue(ana.isFoundBy(" ana OSEI "))

    @Test
    fun anEmailIsFoundHoweverItsCapitalsAreTyped() = assertTrue(ana.isFoundBy("Ana@Example.com "))

    @Test
    fun aPhoneNumberIsFoundHoweverItIsSpaced() = assertTrue(withPhone("780 555 0100").isFoundBy("(780) 555-0100"))

    @Test
    fun aNumberSavedWithACountryCodeIsFoundWithoutIt() = assertTrue(withPhone("+1 780 555 0100").isFoundBy("780-555-0100"))

    @Test
    fun aNumberSavedWithoutACountryCodeIsFoundWithIt() = assertTrue(withPhone("780 555 0100").isFoundBy("+1 780 555 0100"))

    @Test
    fun aNumberFromAnotherCountryIsFoundWithoutItsPlus() = assertTrue(withPhone("+44 20 7123 4567").isFoundBy("44 20 7123 4567"))

    @Test
    fun aNumberFromAnotherCountryIsNotMixedUpWithALocalOne() = assertEquals(false, withPhone("+7 805 550 100").isFoundBy("780 555 0100"))

    @Test
    fun partOfANameFindsNobody() = assertEquals(false, ana.isFoundBy("Ana"))

    @Test
    fun nothingTypedLooksForNothing() = assertEquals(emptyList<String>(), contactsMatching("  "))

    @Test
    fun somethingWithASlashIsNotLookedUp() = assertEquals(emptyList<String>(), contactsMatching("Ana/Ben"))
}
