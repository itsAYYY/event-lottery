package io.github.itsayyy.eventlottery.organizing

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ChangedPlansTest {
    private val before = EventForm(name = "Chess night", date = LocalDate.of(2027, 1, 28), time = LocalTime.of(19, 0), place = "Oak Hall")

    @Test
    fun peopleHearAboutTheDateTheTimeAndThePlace() {
        assertEquals(setOf(Plan.Date), before.plansChangedIn(before.copy(date = LocalDate.of(2027, 1, 29))))
        assertEquals(setOf(Plan.Time), before.plansChangedIn(before.copy(time = LocalTime.of(20, 0))))
        assertEquals(setOf(Plan.Place), before.plansChangedIn(before.copy(place = "Library")))
    }

    @Test
    fun theRestIsNotWorthAnAlert() {
        assertEquals(emptySet<Plan>(), before.plansChangedIn(before.copy(name = "Chess", price = "5", place = "Oak Hall ")))
    }
}
