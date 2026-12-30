package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.profile.Account
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JoinQuestionsTest {
    private val unconfirmed = Account("ana@example.com", isConfirmed = false)

    @Test
    fun nothingIsAskedWhenNothingIsInTheWay() = assertNull(questionBeforeJoining(openEvent(), account = null))

    @Test
    fun aVerifiedAccountIsAskedForBeforeALocation() {
        val strict = openEvent().copy(verifiedOnly = true, needsLocation = true)
        assertEquals(Question.NeedsAccount, questionBeforeJoining(strict, account = null))
        assertEquals(Question.ConfirmEmail, questionBeforeJoining(strict, unconfirmed))
        assertEquals(Question.ShareLocation, questionBeforeJoining(strict, unconfirmed.copy(isConfirmed = true)))
    }

    @Test
    fun joiningSaysWhatIsStillMissing() {
        fun missingAfter(why: JoinResult) = Action.CouldNotJoin(why).questionAfterwards(account = null)
        assertEquals(Question.NeedsProfile, missingAfter(JoinResult.NeedsProfile))
        assertEquals(Question.ShareLocation, missingAfter(JoinResult.NeedsLocation))
        assertEquals(Question.NeedsAccount, missingAfter(JoinResult.NeedsVerifiedAccount))
        assertEquals(Question.CannotFindPhone, Action.CouldNotFindPhone.questionAfterwards(account = null))
        assertNull(missingAfter(JoinResult.Full))
    }
}
