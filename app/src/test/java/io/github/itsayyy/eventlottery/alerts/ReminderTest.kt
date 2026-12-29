package io.github.itsayyy.eventlottery.alerts

import android.app.Notification
import android.app.NotificationManager
import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.PretendFirebase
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

/** Reminding people a day before their time to accept a spot runs out. */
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
        AlertCheck(database, account, CheckMemory(context), PhoneNotifications(context), Clock.fixed(time, ZoneOffset.UTC)).run()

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
        ana.checkAt(deadline)
        assertEquals("when it's over", 0, shown().size)
        ana.checkAt(deadline - Duration.ofMillis(1))
        assertEquals("just before", 1, shown().size)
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
        assertEquals("Your card is still waiting", extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            "Learn to swim. Turn it over by ${deadline.dayText()} at ${deadline.timeText()}.",
            extras.getString(Notification.EXTRA_TEXT),
        )
    }

    @Test
    fun someoneWhoSawTheirResultIsToldToAccept() = runForReal {
        givenPicked(seenDrawAt = pickedAt.saved())
        firebase.personCalled("Ana").checkAt(lastDay)
        val extras = shown().single().extras
        assertEquals("Still want your spot?", extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            "Learn to swim. Accept by ${deadline.dayText()} at ${deadline.timeText()}, or you lose it.",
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
    fun withOneDayToAnswerThereIsNoReminder() = runForReal {
        givenPicked(swim.copy(answerDays = 1))
        firebase.personCalled("Ana").checkAt(pickedAt + Duration.ofHours(1))
        assertEquals(0, shown().size)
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
}
