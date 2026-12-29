package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Event
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class FiltersTest {
    private val friday = startingAt("friday", "2027-01-15T19:00:00Z")
    private val saturday = startingAt("saturday", "2027-01-16T19:00:00Z")
    private val monday = startingAt("monday", "2027-01-18T19:00:00Z")

    private fun startingAt(id: String, start: String) = openEvent(id).copy(startsAt = Instant.parse(start).saved())

    private fun withLimit(id: String, limit: Int?, waiting: Int) =
        friday.copy(id = id, waitingListLimit = limit, waitingCount = waiting)

    private fun shown(filters: Filters, vararg events: Event, zone: ZoneOffset = ZoneOffset.UTC) =
        events.map { ListedEvent(it, isInDraw = false) }.fitting(filters, zone).map { it.event.id }

    @Test
    fun noFiltersShowEverythingInTheSameOrder() =
        assertEquals(listOf("monday", "full", "friday"), shown(Filters(), monday, withLimit("full", limit = 5, waiting = 5), friday))

    @Test
    fun onlyEventsOnADaySomeoneIsFreeAreShown() {
        assertEquals(listOf("friday"), shown(Filters(setOf(FRIDAY)), friday, saturday, monday))
        assertEquals(listOf("friday", "monday"), shown(Filters(setOf(MONDAY, FRIDAY)), friday, saturday, monday))
        assertEquals(emptyList<String>(), shown(Filters(setOf(SUNDAY)), friday, saturday, monday))
    }

    @Test
    fun theDayIsTheOneWhereThePhoneIs() {
        val fridayNight = startingAt("night", "2027-01-16T03:00:00Z")
        val edmonton = ZoneOffset.ofHours(-6)
        assertEquals(listOf("night"), shown(Filters(setOf(FRIDAY)), fridayNight, zone = edmonton))
        assertEquals(emptyList<String>(), shown(Filters(setOf(SATURDAY)), fridayNight, zone = edmonton))
    }

    @Test
    fun aWeeklyEventIsOnTheDayItStarts() {
        val weekly = friday.copy(repeatsWeekly = true)
        assertEquals(listOf("friday"), shown(Filters(setOf(FRIDAY)), weekly))
        assertEquals(emptyList<String>(), shown(Filters(setOf(SATURDAY)), weekly))
    }

    @Test
    fun stillHasRoomHidesFullWaitingLists() {
        val oneLeft = withLimit("one left", limit = 5, waiting = 4)
        val full = withLimit("full", limit = 5, waiting = 5)
        val over = withLimit("over", limit = 5, waiting = 6)
        assertEquals(listOf("one left"), shown(Filters(stillHasRoom = true), oneLeft, full, over))
    }

    @Test
    fun aWaitingListWithNoLimitAlwaysHasRoom() =
        assertEquals(listOf("no limit"), shown(Filters(stillHasRoom = true), withLimit("no limit", limit = null, waiting = 900)))

    @Test
    fun anEventThatIsNotOpenYetCanHaveRoom() {
        val soon = friday.copy(registrationOpensAt = Instant.parse("2027-01-10T19:00:00Z").saved())
        assertEquals(listOf("friday"), shown(Filters(stillHasRoom = true), soon))
    }

    @Test
    fun anEventHasToFitBothFilters() {
        val fullFriday = withLimit("full friday", limit = 5, waiting = 5)
        assertEquals(listOf("friday"), shown(Filters(setOf(FRIDAY), stillHasRoom = true), fullFriday, friday, monday))
    }
}
