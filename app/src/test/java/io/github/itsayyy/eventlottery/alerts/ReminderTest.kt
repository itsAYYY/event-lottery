package io.github.itsayyy.eventlottery.alerts

import android.app.Notification
import android.app.NotificationManager
import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.finding.timeText
import io.github.itsayyy.eventlottery.runForReal
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Reminding people before their time to accept a spot runs out. */
@RunWith(RobolectricTestRunner::class)
class ReminderTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val context = RuntimeEnvironment.getApplication()
    private val phonesList = context.getSystemService(NotificationManager::class.java)

    private val pickedAt = now
    private val deadline = pickedAt + Duration.ofDays(3)
    private val lastDay = pickedAt + Duration.ofDays(2)

    private suspend fun PretendFirebase.Phone.checkAt(time: Instant) =
        Clock.fixed(time, ZoneOffset.UTC).let { clock ->
            val nudges = NudgeRepository(database, account, RemovedNudges(context), clock, ZoneOffset.UTC)
            AlertCheck(database, account, CheckMemory(context), PhoneNotifications(context), nudges, clock).run()
        }

    private fun shown(): List<Notification> = shadowOf(phonesList).allNotifications

    private fun givenPicked(
        event: Event = swim,
        at: Instant = pickedAt,
        status: EntryStatus = EntryStatus.SELECTED,
        seenDrawAt: Timestamp? = null,
    ) {
        firebase.given("events/swim", event.copy(takenSpots = 1))
        val entry = Entry("ana", "swim", "Ana", "ana@example.com", status, joinedAt = at.saved(), selectedAt = at.saved(), seenDrawAt = seenDrawAt)
        firebase.given("events/swim/entries/ana", entry)
    }

    @Test
    fun theReminderComesExactlyADayBefore() = runForReal {
        givenPicked()
        val ana = firebase.personCalled("Ana")
        ana.checkAt(lastDay - Duration.ofMillis(1))
        assertEquals("a moment too early", 0, shown().size)
        ana.checkAt(lastDay)
        assertEquals("a day before", 1, shown().size)
    }

    @Test
    fun aPhoneThatWasOffStillRemindsUntilTheTimeIsOver() = runForReal {
        givenPicked()
        val ana = firebase.personCalled("Ana")
        ana.checkAt(deadline - Duration.ofMillis(1))
        assertEquals("You haven't turned your card yet", shown().single().extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun theReminderComesOnlyOnce() = runForReal {
        givenPicked()
        val ana = firebase.personCalled("Ana")
        ana.checkAt(lastDay)
        phonesList.cancelAll()
        ana.checkAt(lastDay + Duration.ofMinutes(15))
        assertEquals(0, shown().size)
    }

    @Test
    fun someonePickedAgainIsRemindedAgain() = runForReal {
        givenPicked()
        val ana = firebase.personCalled("Ana")
        ana.checkAt(lastDay)
        phonesList.cancelAll()
        givenPicked(at = pickedAt + Duration.ofDays(5))
        ana.checkAt(lastDay + Duration.ofDays(5))
        assertEquals(1, shown().size)
    }

    @Test
    fun theReminderDoesNotGiveAwayAResultThatWasNotSeen() = runForReal {
        givenPicked()
        firebase.personCalled("Ana").checkAt(lastDay)
        val extras = shown().single().extras
        assertEquals("You haven't turned your card yet", extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            "Learn to swim. If you got a spot, answer by ${deadline.dayText()} at ${deadline.timeText()}.",
            extras.getString(Notification.EXTRA_TEXT),
        )
    }

    @Test
    fun someoneWhoSawTheirResultIsToldToAccept() = runForReal {
        givenPicked(seenDrawAt = pickedAt.saved())
        firebase.personCalled("Ana").checkAt(lastDay)
        val extras = shown().single().extras
        assertEquals("1 day left to answer", extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            "Learn to swim. Accept by ${deadline.dayText()} at ${deadline.timeText()}, or you lose your spot.",
            extras.getString(Notification.EXTRA_TEXT),
        )
    }

    @Test
    fun someoneWhoAcceptedIsNotReminded() = runForReal {
        givenPicked(status = EntryStatus.ENROLLED)
        firebase.personCalled("Ana").checkAt(lastDay)
        assertEquals(0, shown().size)
    }

    @Test
    fun withOneDayToAnswerTheReminderComesSixHoursBefore() = runForReal {
        givenPicked(swim.copy(answerDays = 1))
        val ana = firebase.personCalled("Ana")
        ana.checkAt(pickedAt + Duration.ofHours(18) - Duration.ofMillis(1))
        assertEquals("a moment too early", 0, shown().size)
        ana.checkAt(pickedAt + Duration.ofHours(18))
        assertEquals("You haven't turned your card yet", shown().single().extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun withOneDayToAnswerSomeoneWhoWasNotPickedGetsItAtTheSameTime() = runForReal {
        val ana = givenNotPicked(swim.copy(answerDays = 1))
        ana.checkAt(pickedAt + Duration.ofHours(18) - Duration.ofMillis(1))
        assertEquals("a moment too early", 0, shown().size)
        ana.checkAt(pickedAt + Duration.ofHours(18))
        assertEquals("You haven't turned your card yet", shown().single().extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun aRemovedEventRemindsNobody() = runForReal {
        givenPicked(swim.copy(removed = true))
        firebase.personCalled("Ana").checkAt(lastDay)
        assertEquals(0, shown().size)
    }

    @Test
    fun nobodyIsRemindedWithNotificationsOff() = runForReal {
        givenPicked()
        firebase.personCalled("Ana", wantsNotifications = false).checkAt(lastDay)
        assertEquals(0, shown().size)
    }

    /** Ana wasn't picked, and her phone heard about the draw while the app was closed. */
    private suspend fun givenNotPicked(event: Event = swim, seenDrawAt: Timestamp? = null): PretendFirebase.Phone {
        val ana = firebase.personCalled("Ana")
        ana.checkAt(pickedAt)
        firebase.given("events/swim", event.copy(waitingCount = 1, drawnAt = pickedAt.saved()))
        val entry = Entry("ana", "swim", "Ana", "ana@example.com", joinedAt = (pickedAt - Duration.ofDays(4)).saved(), seenDrawAt = seenDrawAt)
        firebase.given("events/swim/entries/ana", entry)
        firebase.given("users/ana/alerts/one", Alert("one", AlertKind.NOT_CHOSEN, "swim", "Learn to swim", "Not this time.", "one", pickedAt.saved()))
        ana.checkAt(pickedAt + Duration.ofMinutes(10))
        phonesList.cancelAll()
        return ana
    }

    @Test
    fun someoneWhoWasNotPickedGetsTheSameReminderAtTheSameTime() = runForReal {
        val ana = givenNotPicked()
        ana.checkAt(lastDay - Duration.ofMillis(1))
        assertEquals("a moment too early", 0, shown().size)
        ana.checkAt(lastDay)
        val extras = shown().single().extras
        assertEquals("You haven't turned your card yet", extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            "Learn to swim. If you got a spot, answer by ${deadline.dayText()} at ${deadline.timeText()}.",
            extras.getString(Notification.EXTRA_TEXT),
        )
        phonesList.cancelAll()
        ana.checkAt(lastDay + Duration.ofMinutes(15))
        assertEquals("and only once", 0, shown().size)
    }

    @Test
    fun someoneWhoSawThatTheyWereNotPickedIsLeftAlone() = runForReal {
        givenNotPicked(seenDrawAt = pickedAt.saved()).checkAt(lastDay)
        assertEquals(0, shown().size)
    }

    @Test
    fun aLaterDrawMovesTheReminderForThoseWhoWereNotPicked() = runForReal {
        val ana = givenNotPicked()
        val secondDraw = pickedAt + Duration.ofDays(1)
        firebase.given("events/swim", swim.copy(waitingCount = 1, drawnAt = secondDraw.saved()))
        ana.checkAt(lastDay)
        assertEquals("a day before the first deadline", 0, shown().size)
        ana.checkAt(lastDay + Duration.ofDays(1))
        assertEquals("a day before the second", 1, shown().size)
    }

    @Test
    fun someonePickedInALaterDrawGetsOnlyOneReminder() = runForReal {
        val ana = givenNotPicked()
        givenPicked(swim.copy(drawnAt = pickedAt.saved()))
        ana.checkAt(lastDay)
        assertEquals(1, shown().size)
    }
}
