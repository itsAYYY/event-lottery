package io.github.itsayyy.eventlottery.organizing

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormStateTest {
    private val wrong = mapOf(
        Field.Place to DraftProblem.PlaceMissing,
        Field.Time to DraftProblem.StartMissing,
        Field.Spots to DraftProblem.SpotsOutOfRange,
    )
    private val start = FormState(EventForm(name = "Chess night", spots = "0", closesOn = LocalDate.of(2027, 1, 18)), problems = wrong)

    @Test
    fun aLaterStepDoesNotHoldBackAnEarlierOne() {
        assertEquals(FormStep.WhenAndWhere, start.next { wrong }.step)
    }

    @Test
    fun goingOnStopsAtTheFirstMistakeAndShowsAllOfThatStep() {
        val stopped = start.copy(step = FormStep.WhenAndWhere).next { wrong }
        assertEquals(FormStep.WhenAndWhere, stopped.step)
        assertEquals(Field.Time, stopped.jumpTo)
        assertEquals(setOf(Field.Time, Field.Place), stopped.shownProblems.keys)
    }

    @Test
    fun aMistakeInAnEarlierStepOpensThatStep() {
        val stopped = start.copy(step = FormStep.WhoGetsIn).next { wrong }
        assertEquals(FormStep.WhenAndWhere, stopped.step)
    }

    @Test
    fun goingBackForgetsWhereToScroll() {
        val back = start.copy(step = FormStep.WhoGetsIn, jumpTo = Field.Spots).back()
        assertEquals(FormStep.WhenAndWhere, back?.step)
        assertNull(back?.jumpTo)
    }

    @Test
    fun leavingAFieldShowsOnlyThatMistake() {
        assertEquals(setOf(Field.Spots), start.leave(Field.Spots).shownProblems.keys)
        assertEquals(emptySet<Field>(), start.leave(Field.Place).shownProblems.keys)
    }
}
