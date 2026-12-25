package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.R
import java.time.Duration
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class EventTextTest {
    private val phone = ZoneOffset.ofHours(-7)

    @Test
    fun timeLeftUsesTheBiggestUnitThatFits() {
        assertEquals(TimeLeft(2, R.plurals.days), timeLeft(noon, noon + Duration.ofHours(71)))
        assertEquals(TimeLeft(1, R.plurals.days), timeLeft(noon, noon + Duration.ofHours(24)))
        assertEquals(TimeLeft(23, R.plurals.hours), timeLeft(noon, noon + Duration.ofHours(24).minusSeconds(1)))
        assertEquals(TimeLeft(59, R.plurals.minutes), timeLeft(noon, noon + Duration.ofMinutes(59)))
    }

    @Test
    fun theLastSecondsAreAMinuteNotNothing() =
        assertEquals(TimeLeft(1, R.plurals.minutes), timeLeft(noon, noon + Duration.ofSeconds(5)))

    @Test
    fun pricesOnlyShowCentsWhenThereAreAny() {
        assertEquals("$15", priceText(1500))
        assertEquals("$7.50", priceText(750))
        assertEquals("$1,200.05", priceText(120_005))
    }

    @Test
    fun datesAreInThePhonesOwnTimeZone() {
        assertEquals("Monday, Jan 4", noon.dayText(phone))
        assertEquals("12:00 PM", noon.timeText(phone))
    }

    @Test
    fun aWeekdayIsOnlyUsedWhenItCanOnlyMeanTheNextOne() {
        assertEquals("Sunday", (noon + Duration.ofDays(6)).shortDayText(noon, phone))
        assertEquals("Jan 11", (noon + Duration.ofDays(7)).shortDayText(noon, phone))
    }
}
