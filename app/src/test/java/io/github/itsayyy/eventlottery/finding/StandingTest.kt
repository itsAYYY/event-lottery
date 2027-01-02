package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StandingTest {
    private val open = openEvent()
    private val closed = open.copy(registrationClosesAt = noon.saved())
    private val drawn = closed.copy(drawnAt = noon.saved(), answerDays = 3)
    private val waiting = Entry("ana", "swim")
    private val picked = waiting.copy(status = EntryStatus.SELECTED, selectedAt = noon.saved(), seenDrawAt = noon.saved())
    private val deadline = noon + Duration.ofDays(3)

    private fun Event.standingOfAna(entry: Entry?) = standingOf("ana", entry, noon)

    @Test
    fun someoneNewSeesWhetherTheyCanJoin() {
        assertEquals(Standing.NotIn(Registration.Open), open.standingOfAna(null))
        assertEquals(Standing.NotIn(Registration.Closed), closed.standingOfAna(null))
    }

    @Test
    fun leavingAnOpenEventCanBeUndone() =
        assertEquals(Standing.InDraw(canComeBack = true), open.standingOfAna(waiting))

    @Test
    fun leavingAfterJoiningClosedCannotBeUndone() =
        assertEquals(Standing.InDraw(canComeBack = false), closed.standingOfAna(waiting))

    @Test
    fun leavingAFullListCannotBeCountedOn() {
        val full = open.copy(waitingListLimit = 5, waitingCount = 5)
        // Their own place opens up when they leave, but someone else could take it first.
        assertEquals(Standing.InDraw(canComeBack = false), full.standingOfAna(waiting))
    }

    @Test
    fun waitingAfterTheDrawMeansNotPicked() = assertEquals(Standing.NotPicked, drawn.standingOfAna(waiting))

    @Test
    fun someonePickedSeesHowLongTheyHave() = assertEquals(Standing.Picked(deadline), drawn.standingOfAna(picked))

    @Test
    fun aResultNobodyTurnedOverIsTheSameForEveryone() {
        val joined = waiting.copy(joinedAt = (noon - Duration.ofDays(1)).saved())
        assertEquals(Standing.ResultReady, drawn.standingOfAna(joined))
        assertEquals(Standing.ResultReady, drawn.standingOfAna(joined.copy(status = EntryStatus.SELECTED, selectedAt = noon.saved())))
    }

    @Test
    fun answeringWorksUntilTheLastMoment() {
        assertEquals(Standing.Picked(deadline), drawn.standingOf("ana", picked, deadline))
        assertEquals(Standing.DidNotAnswer, drawn.standingOf("ana", picked, deadline.plusMillis(1)))
    }

    @Test
    fun acceptingMeansGoing() =
        assertEquals(Standing.Going, drawn.standingOfAna(picked.copy(status = EntryStatus.ENROLLED)))

    @Test
    fun aLostSpotSaysWhy() {
        val cancelled = picked.copy(status = EntryStatus.CANCELLED)
        assertEquals(Standing.GaveUpSpot(canUndo = true), drawn.standingOfAna(cancelled.copy(cancelledBy = CancelledBy.ENTRANT)))
        assertEquals(Standing.DidNotAnswer, drawn.standingOfAna(cancelled.copy(cancelledBy = CancelledBy.NO_ANSWER)))
        assertEquals(Standing.CancelledByOrganizer, drawn.standingOfAna(cancelled.copy(cancelledBy = CancelledBy.ORGANIZER)))
    }

    @Test
    fun givingUpASpotCanBeUndoneInTimeWhileItIsFree() {
        val gaveUp = picked.copy(status = EntryStatus.CANCELLED, cancelledBy = CancelledBy.ENTRANT)
        val full = drawn.copy(takenSpots = drawn.spots)
        assertEquals(Standing.GaveUpSpot(canUndo = true), drawn.standingOf("ana", gaveUp, deadline))
        assertEquals(Standing.GaveUpSpot(canUndo = false), drawn.standingOf("ana", gaveUp, deadline.plusMillis(1)))
        assertEquals(Standing.GaveUpSpot(canUndo = false), full.standingOfAna(gaveUp))
    }

    @Test
    fun organizersNeverSeeJoin() =
        assertEquals(Standing.Organizer(OrganizerRole.Owner, canTakeDown = true), open.standingOf("olga", null, noon))

    @Test
    fun onlyTheLastCoOrganizerCanTakeDownAnEventWhoseOwnerLeft() {
        fun canCarl(vararg organizers: String) =
            (open.copy(organizerIds = organizers.toList()).standingOf("carl", null, noon) as Standing.Organizer).canTakeDown
        assertFalse(canCarl("olga", "carl"))
        assertFalse(canCarl("carl", "dana"))
        assertTrue(canCarl("carl"))
    }

    @Test
    fun whatAListKnowsIsTheSameAsWhatThePageWorksOut() {
        fun fromList(event: Event, entry: Entry?, person: String) =
            (listed(Live.Here(listOf(event)), Live.Here(listOfNotNull(entry)), noon, person) as Live.Here).value.single().details(noon).standing
        val joined = waiting.copy(eventId = open.id)
        assertEquals(open.standingOf("ben", null, noon), fromList(open, null, "ben"))
        assertEquals(open.standingOfAna(joined), fromList(open, joined, "ana"))
        assertEquals(drawn.standingOfAna(picked), fromList(drawn, picked.copy(eventId = drawn.id), "ana"))
        assertEquals(open.standingOf("olga", null, noon), fromList(open, null, "olga"))
    }

    @Test
    fun aRemovedEventIsRemovedForEveryone() {
        val removed = open.copy(removed = true)
        assertEquals(Standing.Removed, removed.standingOfAna(waiting))
        assertEquals(Standing.Removed, removed.standingOf("olga", null, noon))
    }
}
