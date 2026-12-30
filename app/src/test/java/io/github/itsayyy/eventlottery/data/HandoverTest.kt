package io.github.itsayyy.eventlottery.data

import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Olga asks Omar, Ana and Ben at [noon], and each of them gets 24 hours. The event starts 10 days later. */
class HandoverTest {
    private val event = openEvent().copy(organizerIds = listOf("olga", "omar", "ana", "ben"))
    private val handover = Handover(people = listOf("omar", "ana", "ben"), answerHours = 24, turnStartedAt = noon.saved())

    private fun after(hours: Long, minutes: Long = 0): Instant = noon.plus(Duration.ofHours(hours)).plus(Duration.ofMinutes(minutes))

    private fun without(vararg people: String) = event.copy(organizerIds = event.organizerIds - people.toSet())

    @Test
    fun everyoneGetsTheirOwnTimeInOrder() {
        assertEquals(Turn.Of("omar", until = after(24)), handover.turnAt(noon, event))
        assertEquals(Turn.Of("omar", until = after(24)), handover.turnAt(after(23, 59), event))
        assertEquals(Turn.Of("ana", until = after(48)), handover.turnAt(after(24), event))
        assertEquals(Turn.Of("ben", until = after(72)), handover.turnAt(after(71, 59), event))
        assertEquals(Turn.EveryoneSaidNo, handover.turnAt(after(72), event))
    }

    @Test
    fun aNoStartsTheNextOnesTime() {
        val omarSaidNo = handover.copy(turn = 1, turnStartedAt = after(2).saved())
        assertEquals(Turn.Of("ana", until = after(26)), omarSaidNo.turnAt(after(2), event))
        assertEquals(Turn.Of("ben", until = after(50)), omarSaidNo.turnAt(after(26), event))
        val everyoneSaidNo = handover.copy(turn = 3, turnStartedAt = after(3).saved())
        assertEquals(Turn.EveryoneSaidNo, everyoneSaidNo.turnAt(after(3), event))
    }

    @Test
    fun someoneWhoStoppedHelpingIsSkipped() {
        assertEquals(Turn.Of("ana", until = after(48)), handover.turnAt(after(1), without("omar")))
        assertEquals(Turn.Of("ben", until = after(72)), handover.turnAt(after(1), without("omar", "ana")))
        assertEquals(Turn.EveryoneSaidNo, handover.turnAt(after(1), without("omar", "ana", "ben")))
    }

    @Test
    fun theAskingStopsWhenTheEventStarts() {
        val movedEarlier = event.copy(startsAt = after(30).saved())
        assertEquals("their time ends with the start", Turn.Of("ana", until = after(30)), handover.turnAt(after(29), movedEarlier))
        assertEquals(Turn.Stopped, handover.turnAt(after(30), movedEarlier))
        assertEquals("also when everyone said no", Turn.Stopped, handover.turnAt(after(100), movedEarlier))
        assertEquals(Turn.Stopped, handover.turnAt(noon, event.copy(removed = true)))
    }

    @Test
    fun onlyTimesThatFitBeforeTheEventAreOffered() {
        assertEquals(240, event.mostAnswerHours(people = 1, noon))
        assertEquals(80, event.mostAnswerHours(people = 3, noon))
        assertEquals(79, event.mostAnswerHours(people = 3, after(0, 1)))
        assertEquals(1, event.mostAnswerHours(people = 3, after(237)))
        assertEquals(0, event.mostAnswerHours(people = 3, after(237, 1)))
        assertEquals(0, event.mostAnswerHours(people = 1, after(300)))
    }

    /** Weekly swimming lessons that started two days before [noon], so the next one is five days after it. */
    private val weekly = event.copy(startsAt = after(-48).saved(), repeatsWeekly = true)

    @Test
    fun aWeeklyEventStartsAgainEveryWeek() {
        assertEquals("before the first time", after(-48), weekly.nextStart(after(-49)))
        assertEquals(after(120), weekly.nextStart(after(-48)))
        assertEquals(after(120), weekly.nextStart(after(119, 59)))
        assertEquals(after(288), weekly.nextStart(after(120)))
        assertEquals("once, without the switch", after(-48), weekly.copy(repeatsWeekly = false).nextStart(noon))
    }

    @Test
    fun aWeeklyEventIsHandedOverBeforeItsNextTime() {
        assertEquals(40, weekly.mostAnswerHours(people = 3, noon))
        assertEquals(Turn.Of("ben", until = after(72)), handover.turnAt(after(48), weekly))
        val slow = handover.copy(answerHours = 50)
        assertEquals("their time ends with the start", Turn.Of("ben", until = after(120)), slow.turnAt(after(100), weekly))
        assertEquals(Turn.Stopped, slow.turnAt(after(120), weekly))
        assertEquals("and doesn't begin again a week later", Turn.Stopped, slow.turnAt(after(130), weekly))
    }

    @Test
    fun anOwnerWhoLeftIsNotAnOrganizer() {
        assertFalse(event.ownerLeft)
        assertTrue(without("olga").ownerLeft)
    }
}
