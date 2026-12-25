package io.github.itsayyy.eventlottery.organizing

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventDraftTest {
    @Test
    fun aFinishedDraftHasNoProblems() = assertEquals(emptySet<DraftProblem>(), swimDraft.problems(now))

    @Test
    fun anEmptyDraftListsEverythingThatIsMissing() {
        val missing = setOf(
            DraftProblem.NameMissing,
            DraftProblem.PlaceMissing,
            DraftProblem.StartMissing,
            DraftProblem.RegistrationOpeningMissing,
            DraftProblem.RegistrationClosingMissing,
            DraftProblem.SpotsMissing,
        )
        assertEquals(missing, EventDraft().problems(now))
    }

    @Test
    fun spacesDoNotCountAsAName() =
        assertEquals(setOf(DraftProblem.NameMissing), swimDraft.copy(name = "   ").problems(now))

    @Test
    fun spacesDoNotCountAsAPlace() =
        assertEquals(setOf(DraftProblem.PlaceMissing), swimDraft.copy(place = "   ").problems(now))

    @Test
    fun oneLetterTooManyIsTooLong() {
        assertEquals(setOf(DraftProblem.NameTooLong), swimDraft.copy(name = "a".repeat(61)).problems(now))
        assertEquals(setOf(DraftProblem.DescriptionTooLong), swimDraft.copy(description = "a".repeat(401)).problems(now))
        assertEquals(setOf(DraftProblem.PlaceTooLong), swimDraft.copy(place = "a".repeat(81)).problems(now))
    }

    @Test
    fun spacesAtTheEndsDoNotMakeSomethingTooLong() =
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(name = " ${"a".repeat(60)} ").problems(now))

    @Test
    fun anEventHasToEndAfterItStarts() {
        assertEquals(setOf(DraftProblem.EndsBeforeItStarts), swimDraft.copy(endsAt = swimDraft.startsAt).problems(now))
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(endsAt = swimDraft.startsAt!! + Duration.ofMinutes(1)).problems(now))
    }

    @Test
    fun registrationHasToCloseAfterItOpens() {
        val opens = now + Duration.ofDays(1)
        val draft = swimDraft.copy(registrationOpensAt = opens)
        assertEquals(setOf(DraftProblem.RegistrationClosesBeforeItOpens), draft.copy(registrationClosesAt = opens).problems(now))
        assertEquals(emptySet<DraftProblem>(), draft.copy(registrationClosesAt = opens + Duration.ofMinutes(1)).problems(now))
    }

    @Test
    fun registrationCanCloseWhenTheEventStartsButNotLater() {
        val starts = swimDraft.startsAt!!
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(registrationClosesAt = starts).problems(now))
        assertEquals(
            setOf(DraftProblem.RegistrationClosesAfterTheStart),
            swimDraft.copy(registrationClosesAt = starts + Duration.ofMinutes(1)).problems(now),
        )
    }

    @Test
    fun registrationCannotBeOverAlready() {
        assertEquals(setOf(DraftProblem.RegistrationAlreadyOver), swimDraft.copy(registrationClosesAt = now).problems(now))
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(registrationClosesAt = now + Duration.ofMinutes(1)).problems(now))
    }

    @Test
    fun aFreeEventIsFineButANegativePriceIsNot() {
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(priceCents = 0).problems(now))
        assertEquals(setOf(DraftProblem.PriceBelowZero), swimDraft.copy(priceCents = -1).problems(now))
    }

    @Test
    fun anEventNeedsAtLeastOneSpotAndHasAMaximum() {
        assertEquals(setOf(DraftProblem.SpotsOutOfRange), swimDraft.copy(spots = 0).problems(now))
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(spots = 1).problems(now))
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(spots = 999).problems(now))
        assertEquals(setOf(DraftProblem.SpotsOutOfRange), swimDraft.copy(spots = 1000).problems(now))
    }

    @Test
    fun theWaitingListLimitIsOptionalButNeverZero() {
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(waitingListLimit = null).problems(now))
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(spots = 1, waitingListLimit = 1).problems(now))
        assertTrue(DraftProblem.WaitingListLimitBelowOne in swimDraft.copy(waitingListLimit = 0).problems(now))
    }

    @Test
    fun theWaitingListHoldsAtLeastAsManyPeopleAsThereAreSpots() {
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(spots = 20, waitingListLimit = 20).problems(now))
        assertEquals(setOf(DraftProblem.WaitingListLimitBelowSpots), swimDraft.copy(spots = 20, waitingListLimit = 19).problems(now))
    }

    @Test
    fun anEventCannotStartInThePast() =
        assertTrue(DraftProblem.StartsInThePast in swimDraft.copy(startsAt = now).problems(now))

    @Test
    fun peopleGetBetweenOneAndFourteenDaysToAnswer() {
        assertEquals(setOf(DraftProblem.AnswerDaysOutOfRange), swimDraft.copy(answerDays = 0).problems(now))
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(answerDays = 1).problems(now))
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(answerDays = 14).problems(now))
        assertEquals(setOf(DraftProblem.AnswerDaysOutOfRange), swimDraft.copy(answerDays = 15).problems(now))
    }
}
