package io.github.itsayyy.eventlottery.organizing

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EventFormTest {
    /** A fixed distance from UTC, because places change their clocks and not every computer knows yet. */
    private val zone = ZoneId.of("UTC-7")

    /** Noon on January 4. */
    private val now = Instant.parse("2027-01-04T19:00:00Z")

    private val chess = EventForm(
        name = "Rooftop chess night",
        date = LocalDate.of(2027, 1, 28),
        time = LocalTime.of(19, 0),
        place = "Oak Hall, rooftop",
        price = "5",
        spots = "16",
        opensOn = LocalDate.of(2027, 1, 4),
        closesOn = LocalDate.of(2027, 1, 18),
    )

    private fun EventForm.problems() = problems(now, zone)

    @Test
    fun aFinishedFormHasNoProblems() = assertEquals(emptyMap<Field, DraftProblem>(), chess.problems())

    @Test
    fun daysAndTimesAreTheOrganizersOwn() {
        val draft = chess.toDraft(zone)
        assertEquals(Instant.parse("2027-01-29T02:00:00Z"), draft.startsAt)
        assertEquals(Instant.parse("2027-01-04T07:00:00Z"), draft.registrationOpensAt)
    }

    @Test
    fun peopleCanJoinUntilTheLastDayIsOver() =
        assertEquals(Instant.parse("2027-01-19T07:00:00Z"), chess.toDraft(zone).registrationClosesAt)

    @Test
    fun joiningCanCloseTheDayBeforeTheEventButNotOnTheDay() {
        val eventDay = chess.date!!
        assertEquals(emptyMap<Field, DraftProblem>(), chess.copy(closesOn = eventDay.minusDays(1)).problems())
        assertEquals(
            mapOf(Field.Closes to DraftProblem.RegistrationClosesAfterTheStart),
            chess.copy(closesOn = eventDay).problems(),
        )
    }

    @Test
    fun joiningCanCloseTodayButNotYesterday() {
        val today = LocalDate.of(2027, 1, 4)
        assertEquals(emptyMap<Field, DraftProblem>(), chess.copy(closesOn = today).problems())
        assertEquals(
            DraftProblem.RegistrationAlreadyOver,
            chess.copy(opensOn = today.minusDays(3), closesOn = today.minusDays(1)).problems()[Field.Closes],
        )
    }

    @Test
    fun openingAfterClosingIsAMistakeInTheOpeningDay() {
        val closes = chess.closesOn!!
        assertEquals(emptyMap<Field, DraftProblem>(), chess.copy(opensOn = closes).problems())
        assertEquals(
            mapOf(Field.Opens to DraftProblem.RegistrationClosesBeforeItOpens),
            chess.copy(opensOn = closes.plusDays(1)).problems(),
        )
    }

    @Test
    fun aMissingDayAndAMissingTimeAreTwoMistakes() {
        val missing = DraftProblem.StartMissing
        assertEquals(mapOf(Field.Date to missing, Field.Time to missing), chess.copy(date = null, time = null).problems())
        assertEquals(mapOf(Field.Time to missing), chess.copy(time = null).problems())
    }

    @Test
    fun aDayThatIsOverIsAMistakeBeforeThereIsATime() {
        val today = LocalDate.of(2027, 1, 4)
        assertEquals(DraftProblem.StartsInThePast, chess.copy(date = today.minusDays(1), time = null).problems()[Field.Date])
        assertNull(chess.copy(date = today, time = null).problems()[Field.Date])
    }

    @Test
    fun pricesAreSavedInCents() {
        assertEquals(500, chess.toDraft(zone).priceCents)
        assertEquals(750, chess.copy(price = "7.5").toDraft(zone).priceCents)
        assertEquals(1999, chess.copy(price = "19.99").toDraft(zone).priceCents)
        assertEquals(0, chess.copy(price = "").toDraft(zone).priceCents)
        assertEquals(0, chess.copy(price = ".").toDraft(zone).priceCents)
    }

    @Test
    fun onlyPricesCanBeTypedAsAPrice() {
        assertEquals("7.50", typedPrice("7,50"))
        assertNull(typedPrice("7.505"))
        assertNull(typedPrice("five"))
        assertNull(typedPrice("-5"))
    }

    @Test
    fun aLimitThatIsOnNeedsANumber() {
        assertEquals(DraftProblem.WaitingListLimitBelowOne, chess.copy(hasLimit = true).problems()[Field.Limit])
        assertEquals(emptyMap<Field, DraftProblem>(), chess.copy(hasLimit = true, limit = "16").problems())
        assertEquals(DraftProblem.WaitingListLimitBelowSpots, chess.copy(hasLimit = true, limit = "15").problems()[Field.Limit])
    }

    @Test
    fun aLimitThatIsOffIsIgnored() =
        assertNull(chess.copy(hasLimit = false, limit = "3").toDraft(zone).waitingListLimit)

    @Test
    fun aSavedEventFillsInTheSameForm() {
        val full = chess.copy(description = "Boards are set up.", price = "7.50", hasLimit = true, limit = "40", inviteOnly = true, needsLocation = true, verifiedOnly = true, answerDays = 5)
        assertEquals(full, full.toDraft(zone).toEvent("olga", "Olga").toForm(zone))
        assertEquals(chess, chess.toDraft(zone).toEvent("olga", "Olga").toForm(zone))
    }
}
