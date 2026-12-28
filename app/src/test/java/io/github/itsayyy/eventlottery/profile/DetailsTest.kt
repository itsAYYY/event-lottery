package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.data.Profile
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailsTest {
    private val ana = Details("Ana", "ana@example.com")

    private fun assertProblems(details: Details, vararg problems: DetailProblem) =
        assertEquals(problems.toSet(), details.problems())

    @Test
    fun thePhoneNumberCanStayEmpty() {
        assertProblems(ana)
        assertProblems(ana.copy(phone = "  "))
    }

    @Test
    fun spacesAreNotAName() = assertProblems(ana.copy(name = "   "), DetailProblem.NameMissing)

    @Test
    fun aNameHasAtMost80Letters() {
        assertProblems(ana.copy(name = " ${"a".repeat(80)} "))
        assertProblems(ana.copy(name = "a".repeat(81)), DetailProblem.NameTooLong)
    }

    @Test
    fun anEmailNeedsBothHalves() {
        assertProblems(ana.copy(email = ""), DetailProblem.EmailInvalid)
        assertProblems(ana.copy(email = "ana"), DetailProblem.EmailInvalid)
        assertProblems(ana.copy(email = "ana@example"), DetailProblem.EmailInvalid)
        assertProblems(ana.copy(email = "ana maria@example.com"), DetailProblem.EmailInvalid)
    }

    @Test
    fun anEmailHasAtMost254Letters() {
        assertProblems(ana.copy(email = "a".repeat(242) + "@example.com"))
        assertProblems(ana.copy(email = "a".repeat(243) + "@example.com"), DetailProblem.EmailInvalid)
    }

    @Test
    fun aPhoneNumberHas7To15Digits() {
        assertProblems(ana.copy(phone = "555-0100"))
        assertProblems(ana.copy(phone = "555-010"), DetailProblem.PhoneInvalid)
        assertProblems(ana.copy(phone = "+123456789012345"))
        assertProblems(ana.copy(phone = "+1234567890123456"), DetailProblem.PhoneInvalid)
    }

    @Test
    fun wordsAreNotAPhoneNumber() = assertProblems(ana.copy(phone = "call me"), DetailProblem.PhoneInvalid)

    @Test
    fun everyProblemIsNamedAtOnce() {
        assertProblems(Details("", "ana", "1"), DetailProblem.NameMissing, DetailProblem.EmailInvalid, DetailProblem.PhoneInvalid)
    }

    @Test
    fun theyAreSavedInOneSpelling() {
        val typed = Details(" Ana ", " Ana@Example.com ", "(780) 555-0100")
        assertEquals(Profile("Ana", "ana@example.com", "7805550100"), typed.asProfile())
    }
}
