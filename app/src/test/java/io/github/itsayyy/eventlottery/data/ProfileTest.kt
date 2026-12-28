package io.github.itsayyy.eventlottery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileTest {
    @Test
    fun emailsAreSavedInOneSpelling() = assertEquals("ana@example.com", cleanEmail("  Ana@Example.com "))

    @Test
    fun phoneNumbersKeepOnlyTheirDigits() = assertEquals("7805550100", cleanPhone("(780) 555-0100"))

    @Test
    fun countryCodesKeepTheirPlus() = assertEquals("+17805550100", cleanPhone("+1 780 555 0100"))

    @Test
    fun anEmptyPhoneNumberIsNoPhoneNumber() = assertNull(cleanPhone("  "))

    @Test
    fun peopleAreFoundByNameEmailAndPhone() {
        val ana = Profile("Ana Osei", "ana@example.com", "+17805550100")
        assertEquals(listOf("name:ana osei", "email:ana@example.com", "phone:+17805550100"), ana.contacts())
    }

    @Test
    fun peopleWithoutAPhoneAreFoundByNameAndEmail() {
        assertEquals(listOf("name:ana", "email:ana@example.com"), Profile("Ana", "ana@example.com").contacts())
    }

    @Test
    fun aNameOrEmailWithASlashIsLeftOut() {
        assertEquals(listOf("email:ana@example.com"), Profile("Ana/Bea", "ana@example.com").contacts())
        assertEquals(listOf("name:ana"), Profile("Ana", "ana/work@example.com").contacts())
    }
}
