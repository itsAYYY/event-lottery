package io.github.itsayyy.eventlottery.organizing

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test

class EventDraftTest {
    @Test
    fun aFinishedDraftHasNoProblems() = assertEquals(emptySet<DraftProblem>(), swimDraft.problems())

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
        assertEquals(missing, EventDraft().problems())
    }

    @Test
    fun spacesDoNotCountAsAName() =
        assertEquals(setOf(DraftProblem.NameMissing), swimDraft.copy(name = "   ").problems())

    @Test
    fun spacesDoNotCountAsAPlace() =
        assertEquals(setOf(DraftProblem.PlaceMissing), swimDraft.copy(place = "   ").problems())

    @Test
    fun oneLetterTooManyIsTooLong() {
        assertEquals(setOf(DraftProblem.NameTooLong), swimDraft.copy(name = "a".repeat(81)).problems())
        assertEquals(setOf(DraftProblem.DescriptionTooLong), swimDraft.copy(description = "a".repeat(2001)).problems())
        assertEquals(setOf(DraftProblem.PlaceTooLong), swimDraft.copy(place = "a".repeat(201)).problems())
    }

    @Test
    fun spacesAtTheEndsDoNotMakeSomethingTooLong() =
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(name = " ${"a".repeat(80)} ").problems())

    @Test
    fun anEventHasToEndAfterItStarts() {
        assertEquals(setOf(DraftProblem.EndsBeforeItStarts), swimDraft.copy(endsAt = swimDraft.startsAt).problems())
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(endsAt = swimDraft.startsAt!! + Duration.ofMinutes(1)).problems())
    }

    @Test
    fun aFreeEventIsFineButANegativePriceIsNot() {
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(priceCents = 0).problems())
        assertEquals(setOf(DraftProblem.PriceBelowZero), swimDraft.copy(priceCents = -1).problems())
    }

    @Test
    fun anEventNeedsAtLeastOneSpotAndHasAMaximum() {
        assertEquals(setOf(DraftProblem.SpotsOutOfRange), swimDraft.copy(spots = 0).problems())
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(spots = 1).problems())
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(spots = 10_000).problems())
        assertEquals(setOf(DraftProblem.SpotsOutOfRange), swimDraft.copy(spots = 10_001).problems())
    }

    @Test
    fun peopleGetBetweenOneAndThirtyDaysToAnswer() {
        assertEquals(setOf(DraftProblem.AnswerDaysOutOfRange), swimDraft.copy(answerDays = 0).problems())
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(answerDays = 1).problems())
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(answerDays = 30).problems())
        assertEquals(setOf(DraftProblem.AnswerDaysOutOfRange), swimDraft.copy(answerDays = 31).problems())
    }
}
