package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MyCardsTest {
    private val owner = Standing.Organizer(OrganizerRole.Owner, canTakeDown = true)
    private val closed = openEvent().copy(registrationClosesAt = noon.saved(), waitingCount = 5)

    private fun card(id: String, standing: Standing, startsInDays: Long = 10, change: Event.() -> Event = { this }) =
        EventDetails(openEvent(id).copy(startsAt = (noon + Duration.ofDays(startsInDays)).saved()).change(), standing)

    private fun List<EventDetails>.ids() = map { it.event.id }

    @Test
    fun whatNeedsAnAnswerComesFirstAndWhatIsSettledComesLast() {
        val joined = listOf(
            card("going", Standing.Going),
            card("not picked", Standing.NotPicked),
            card("in", Standing.InDraw(canComeBack = true)),
            card("face down", Standing.ResultReady),
            card("later", Standing.Picked(noon + Duration.ofDays(3))),
            card("sooner", Standing.Picked(noon + Duration.ofDays(1))),
        )
        assertEquals(listOf("face down", "sooner", "later", "in", "not picked", "going"), cardsOf(joined, emptyList(), noon).joined.ids())
    }

    @Test
    fun onlyDrawsWithoutNamesAreWaiting() {
        val joined = listOf(
            card("open", Standing.InDraw(canComeBack = true)),
            card("closed", Standing.InDraw(canComeBack = false)),
            card("drawn", Standing.NotPicked),
        )
        assertEquals(listOf("open", "closed"), cardsOf(joined, emptyList(), noon).waiting.ids())
    }

    @Test
    fun anEventToDrawForComesBeforeTheOnesThatStartSooner() {
        val running = listOf(
            card("later", owner, startsInDays = 9),
            card("sooner", owner, startsInDays = 2),
            card("to draw", owner, startsInDays = 20) { copy(registrationClosesAt = noon.saved(), waitingCount = 1) },
        )
        assertEquals(listOf("to draw", "sooner", "later"), cardsOf(emptyList(), running, noon).running.ids())
    }

    @Test
    fun whatIsOverGoesToEarlierWithTheNewestFirst() {
        val joined = listOf(
            card("went", Standing.Going, startsInDays = -9),
            card("gave up", Standing.GaveUpSpot(canUndo = false), startsInDays = 5),
            card("too late", Standing.DidNotAnswer, startsInDays = 6),
            card("taken back", Standing.CancelledByOrganizer, startsInDays = 7),
        )
        val running = listOf(card("ran", owner, startsInDays = -1), card("taken down", Standing.Removed, startsInDays = 8))
        val cards = cardsOf(joined, running, noon)
        assertEquals(listOf("taken down", "taken back", "too late", "gave up", "ran", "went"), cards.earlier.ids())
        assertEquals(MyCards(earlier = cards.earlier), cards)
    }

    @Test
    fun anEventIsOverTheMomentItStarts() {
        assertEquals(listOf("swim"), cardsOf(listOf(card("swim", Standing.Going, startsInDays = 0)), emptyList(), noon).earlier.ids())
        val justBefore = noon - Duration.ofSeconds(1)
        assertEquals(listOf("swim"), cardsOf(listOf(card("swim", Standing.Going, startsInDays = 0)), emptyList(), justBefore).joined.ids())
    }

    @Test
    fun itIsTimeToDrawOnceJoiningHasClosedAndSomeoneIsWaiting() {
        assertTrue(closed.isTimeToDraw(noon))
        assertFalse(closed.isTimeToDraw(noon - Duration.ofSeconds(1)))
        assertFalse(closed.copy(waitingCount = 0).isTimeToDraw(noon))
        assertFalse(closed.copy(drawnAt = noon.saved()).isTimeToDraw(noon))
    }

    @Test
    fun someoneWithoutAnythingHasNoCards() {
        assertTrue(cardsOf(emptyList(), emptyList(), noon).isEmpty)
        assertFalse(cardsOf(listOf(card("swim", Standing.NotIn(Registration.Closed), startsInDays = -1)), emptyList(), noon).isEmpty)
    }
}
