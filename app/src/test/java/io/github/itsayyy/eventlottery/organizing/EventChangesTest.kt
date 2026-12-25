package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.Timestamp
import java.lang.reflect.Modifier
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test

class EventChangesTest {
    private val swim = swimDraft.toEvent("olga", "Olga")

    @Test
    fun openingAnEventToChangeItShowsWhatWasSaved() {
        assertEquals(swimDraft, swim.toDraft())
        assertEquals(chessDraft, chessDraft.toEvent("olga", "Olga").toDraft())
    }

    @Test
    fun onlyWhatChangedIsSaved() =
        assertEquals(mapOf("spots" to 25), changedFields(swimDraft, swimDraft.copy(spots = 25)))

    @Test
    fun extraSpacesAreNotAChange() =
        assertEquals(emptyMap<String, Any?>(), changedFields(swimDraft, swimDraft.copy(name = "Learn to swim ")))

    @Test
    fun takingSomethingAwayIsAChange() {
        val limited = swimDraft.copy(waitingListLimit = 50)
        assertEquals(mapOf("waitingListLimit" to null), changedFields(limited, swimDraft))
    }

    /** Fails when a draft gets something new that editing forgets about. */
    @Test
    fun everythingInADraftCanBeChanged() {
        val inADraft = EventDraft::class.java.declaredFields.filterNot { Modifier.isStatic(it.modifiers) }.map { it.name }
        assertEquals(inADraft.toSet(), changedFields(swimDraft, chessDraft).keys)
    }

    @Test
    fun anEventCanBeChangedAfterRegistrationCloses() {
        val later = swimDraft.registrationClosesAt!! + Duration.ofDays(1)
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(place = "Pool").problemsChanging(swim, later))
    }

    @Test
    fun anEventCanBeChangedWhileItIsOn() {
        val during = swimDraft.startsAt!! + Duration.ofMinutes(5)
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(place = "Pool").problemsChanging(swim, during))
    }

    @Test
    fun registrationCannotBeMovedToATimeThatIsOver() {
        val later = swimDraft.registrationClosesAt!! + Duration.ofDays(1)
        val moved = swimDraft.copy(registrationClosesAt = later - Duration.ofHours(1))
        assertEquals(setOf(DraftProblem.RegistrationAlreadyOver), moved.problemsChanging(swim, later))
    }

    @Test
    fun spotsCannotDropBelowTheOnesAlreadyTaken() {
        val drawn = swim.copy(takenSpots = 12)
        assertEquals(emptySet<DraftProblem>(), swimDraft.copy(spots = 12).problemsChanging(drawn, now))
        assertEquals(setOf(DraftProblem.SpotsAlreadyTaken), swimDraft.copy(spots = 11).problemsChanging(drawn, now))
    }

    @Test
    fun theTimeToAnswerIsFixedOnceNamesWereDrawn() {
        val drawn = swim.copy(drawnAt = Timestamp(now))
        val longer = swimDraft.copy(answerDays = 5)
        assertEquals(emptySet<DraftProblem>(), longer.problemsChanging(swim, now))
        assertEquals(setOf(DraftProblem.AnswerDaysAlreadyPromised), longer.problemsChanging(drawn, now))
        assertEquals(emptySet<DraftProblem>(), swimDraft.problemsChanging(drawn, now))
    }
}
