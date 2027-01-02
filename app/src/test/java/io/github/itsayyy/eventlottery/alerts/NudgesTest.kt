package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

/** When organizers are nudged to write to people, and about what. */
class NudgesTest {
    /** A fixed one, because countries change their rules about summer time. */
    private val zone = ZoneOffset.ofHours(-6)

    /** Saturday, January 9 at 8:00 PM there. That's already Sunday in London. */
    private val start = Instant.parse("2027-01-10T02:00:00Z")
    private val games = openEvent("games", start).copy(startsAt = start.saved())
    private val going = listOf(Entry("ana", "games", "Ana", status = EntryStatus.ENROLLED))

    private fun at(time: String) = Instant.parse(time)

    private fun picked(id: String, at: Instant) = Entry(id, "games", id, status = EntryStatus.SELECTED, selectedAt = at.saved())

    @Test
    fun theNudgeForTomorrowLastsTheWholeDayBefore() {
        val expected = listOf(Nudge.Tomorrow(games, going = 1, LocalDate.of(2027, 1, 9)))
        assertEquals("Thursday, just before midnight", emptyList<Nudge>(), games.nudges(going, at("2027-01-08T05:59:59Z"), zone))
        assertEquals("Friday, at midnight", expected, games.nudges(going, at("2027-01-08T06:00:00Z"), zone))
        assertEquals("Friday, just before midnight", expected, games.nudges(going, at("2027-01-09T05:59:59Z"), zone))
        assertEquals("Saturday, at midnight", emptyList<Nudge>(), games.nudges(going, at("2027-01-09T06:00:00Z"), zone))
    }

    @Test
    fun aWeeklyEventNudgesEveryWeek() {
        val weekly = games.copy(repeatsWeekly = true)
        val threeWeeksLater = at("2027-01-29T18:00:00Z")
        assertEquals(listOf(Nudge.Tomorrow(weekly, 1, LocalDate.of(2027, 1, 30))), weekly.nudges(going, threeWeeksLater, zone))
        assertEquals("only once", emptyList<Nudge>(), games.nudges(going, threeWeeksLater, zone))
        assertEquals("not before the first one", emptyList<Nudge>(), weekly.nudges(going, at("2027-01-01T18:00:00Z"), zone))
    }

    @Test
    fun organizersCanDrawFromTheMomentJoiningClosesUntilTheEventStarts() {
        val waiting = games.copy(
            registrationOpensAt = at("2027-01-01T18:00:00Z").saved(),
            registrationClosesAt = at("2027-01-05T18:00:00Z").saved(),
            waitingCount = 9,
        )
        val expected = listOf(Nudge.DrawNames(waiting, people = 9))
        fun nudgesAt(time: String) = waiting.nudges(emptyList(), at(time), zone)
        assertEquals("still open", emptyList<Nudge>(), nudgesAt("2027-01-05T17:59:59Z"))
        assertEquals("just closed", expected, nudgesAt("2027-01-05T18:00:00Z"))
        assertEquals("already started", emptyList<Nudge>(), nudgesAt("2027-01-10T02:00:00Z"))
        val later = at("2027-01-06T18:00:00Z")
        assertEquals("already drawn", emptyList<Nudge>(), waiting.copy(drawnAt = later.saved()).nudges(emptyList(), later, zone))
        assertEquals("nobody joined", emptyList<Nudge>(), waiting.copy(waitingCount = 0).nudges(emptyList(), later, zone))
    }

    @Test
    fun nobodyToWriteToMeansNoNudge() {
        val onlyPicked = listOf(picked("ben", at("2027-01-08T12:00:00Z")))
        assertEquals(emptyList<Nudge>(), games.nudges(onlyPicked, at("2027-01-08T18:00:00Z"), zone))
    }

    @Test
    fun peopleWithADayLeftAreCountedUntilTheirTimeIsOver() {
        val drawn = at("2026-12-20T12:00:00Z")
        val deadline = drawn + Duration.ofDays(3)
        val people = listOf(picked("ana", drawn), picked("ben", drawn), picked("cara", drawn + Duration.ofDays(1)))
        fun nudgesAt(now: Instant) = games.nudges(people, now, zone)
        val expected = listOf(Nudge.NotAnswered(games, people = 2, deadline))
        assertEquals("a moment too early", emptyList<Nudge>(), nudgesAt(deadline - Duration.ofDays(1) - Duration.ofMillis(1)))
        assertEquals("a day before", expected, nudgesAt(deadline - Duration.ofDays(1)))
        assertEquals("just before the end", expected.first().deadline, (nudgesAt(deadline - Duration.ofMillis(1)).single() as Nudge.NotAnswered).deadline)
        val onlyCara = listOf(Nudge.NotAnswered(games, people = 1, deadline + Duration.ofDays(1)))
        assertEquals("when their time is over", onlyCara, nudgesAt(deadline))
    }

    @Test
    fun withOneDayToAnswerTheNudgeComesSixHoursBefore() {
        val drawn = at("2026-12-20T12:00:00Z")
        val hurry = games.copy(answerDays = 1)
        val sixHoursBefore = drawn + Duration.ofHours(18)
        fun nudgesAt(time: Instant) = hurry.nudges(listOf(picked("ana", drawn)), time, zone)
        assertEquals("a moment too early", emptyList<Nudge>(), nudgesAt(sixHoursBefore - Duration.ofMillis(1)))
        assertEquals(listOf(Nudge.NotAnswered(hurry, people = 1, drawn + Duration.ofDays(1))), nudgesAt(sixHoursBefore))
    }
}
