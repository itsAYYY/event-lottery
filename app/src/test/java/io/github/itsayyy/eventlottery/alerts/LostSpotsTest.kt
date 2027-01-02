package io.github.itsayyy.eventlottery.alerts

import android.app.Notification
import android.app.NotificationManager
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.finding.saved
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

/** Telling people once when a spot they never answered for is gone. */
@RunWith(RobolectricTestRunner::class)
class LostSpotsTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val context = RuntimeEnvironment.getApplication()
    private val phonesList = context.getSystemService(NotificationManager::class.java)

    private val pickedAt = now
    private val deadline = pickedAt + Duration.ofDays(3)

    private suspend fun PretendFirebase.Phone.checkAt(time: Instant) =
        Clock.fixed(time, ZoneOffset.UTC).let { clock ->
            val nudges = NudgeRepository(database, account, RemovedNudges(context), clock, ZoneOffset.UTC)
            AlertCheck(database, account, CheckMemory(context), PhoneNotifications(context), nudges, clock).run()
        }

    private fun titles(): List<String?> = shadowOf(phonesList).allNotifications.map { it.extras.getString(Notification.EXTRA_TITLE) }

    private val late = listOf("You didn't answer in time")
    private val takenBack = listOf("The organizer took back your spot")
    private val drawn = listOf("The names are drawn")

    private fun givenSpot(status: EntryStatus = EntryStatus.SELECTED, cancelledBy: CancelledBy? = null, event: Event = swim, at: Instant = pickedAt) {
        firebase.given("events/swim", event.copy(drawnAt = at.saved(), takenSpots = 1))
        val joinedAt = (pickedAt - Duration.ofDays(4)).saved()
        val entry = Entry("ana", "swim", "Ana", "ana@example.com", status, joinedAt, selectedAt = at.saved(), cancelledBy = cancelledBy)
        firebase.given("events/swim/entries/ana", entry)
    }

    private fun givenResult(kind: AlertKind = AlertKind.CHOSEN) =
        firebase.given("users/ana/alerts/one", Alert("one", kind, "swim", "Learn to swim", "", "one", pickedAt.saved()))

    /** Ana's phone, which was on before the draw and heard about her spot. */
    private suspend fun givenAnaHeard(wantsNotifications: Boolean = true): PretendFirebase.Phone {
        val ana = firebase.personCalled("Ana", wantsNotifications)
        ana.checkAt(pickedAt)
        givenSpot()
        givenResult()
        ana.checkAt(pickedAt + Duration.ofMinutes(10))
        return ana
    }

    @Test
    fun theyHearRightAfterTheirTimeRanOut() = runForReal {
        val ana = givenAnaHeard()
        ana.checkAt(deadline)
        phonesList.cancelAll()
        ana.checkAt(deadline + Duration.ofMillis(1))
        assertEquals(late, titles())
        val shown = shadowOf(phonesList).allNotifications.single()
        assertEquals("Learn to swim. Your spot is gone, and it can go to someone else now.", shown.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(eventLink("swim"), shadowOf(shown.contentIntent).savedIntent.dataString)
    }

    @Test
    fun itTakesThePlaceOfWhatIsNotTrueAnyMore() = runForReal {
        val ana = givenAnaHeard()
        assertEquals(drawn, titles())
        ana.checkAt(deadline + Duration.ofMinutes(1))
        assertEquals(late, titles())
    }

    @Test
    fun theyHearItOnlyOnceAlsoWhenTheOrganizerDrawsSomeoneElseLater() = runForReal {
        val ana = givenAnaHeard()
        ana.checkAt(deadline + Duration.ofMinutes(1))
        phonesList.cancelAll()
        ana.checkAt(deadline + Duration.ofMinutes(16))
        givenSpot(EntryStatus.CANCELLED, CancelledBy.NO_ANSWER)
        ana.checkAt(deadline + Duration.ofMinutes(31))
        ana.checkAt(deadline + Duration.ofMinutes(46))
        assertEquals(emptyList<String>(), titles())
    }

    @Test
    fun theyHearWhenTheOrganizerTookItBack() = runForReal {
        val ana = givenAnaHeard()
        givenSpot(EntryStatus.CANCELLED, CancelledBy.ORGANIZER)
        ana.checkAt(pickedAt + Duration.ofHours(1))
        assertEquals(takenBack, titles())
        val shown = shadowOf(phonesList).allNotifications.single()
        assertEquals("Learn to swim. They took it back because you hadn't answered yet.", shown.extras.getString(Notification.EXTRA_TEXT))
        phonesList.cancelAll()
        ana.checkAt(pickedAt + Duration.ofHours(2))
        assertEquals("only once", emptyList<String>(), titles())
    }

    @Test
    fun whenTheSpotIsAlreadyGoneTheyOnlyHearThat() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.checkAt(pickedAt)
        givenSpot()
        givenResult()
        ana.checkAt(deadline + Duration.ofMinutes(1))
        assertEquals("time ran out", late, titles())
    }

    @Test
    fun whenItWasTakenBackBeforeTheyHeardTheyOnlyHearThat() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.checkAt(pickedAt)
        givenSpot(EntryStatus.CANCELLED, CancelledBy.ORGANIZER)
        givenResult()
        ana.checkAt(pickedAt + Duration.ofHours(1))
        assertEquals(takenBack, titles())
    }

    @Test
    fun someoneWhoWasNotPickedStillHearsThatTheResultIsReady() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.checkAt(pickedAt)
        firebase.given("events/swim", swim.copy(drawnAt = pickedAt.saved(), waitingCount = 1))
        firebase.givenEntry("Ana")
        givenResult(AlertKind.NOT_CHOSEN)
        ana.checkAt(deadline + Duration.ofMinutes(1))
        assertEquals(drawn, titles())
    }

    @Test
    fun someoneWhoAnsweredHearsNothing() = runForReal {
        val ana = givenAnaHeard()
        phonesList.cancelAll()
        givenSpot(EntryStatus.CANCELLED, CancelledBy.ENTRANT)
        ana.checkAt(pickedAt + Duration.ofHours(1))
        givenSpot(EntryStatus.ENROLLED)
        ana.checkAt(deadline + Duration.ofHours(1))
        assertEquals(emptyList<String>(), titles())
    }

    @Test
    fun someonePickedAgainHearsAgain() = runForReal {
        val ana = givenAnaHeard()
        ana.checkAt(deadline + Duration.ofMinutes(1))
        phonesList.cancelAll()
        val again = deadline + Duration.ofDays(1)
        givenSpot(at = again)
        ana.checkAt(again + Duration.ofMinutes(1))
        ana.checkAt(again + Duration.ofDays(3) + Duration.ofMinutes(1))
        assertEquals(late, titles())
    }

    @Test
    fun aNewPhoneStaysQuietAboutSpotsThatWereLostBefore() = runForReal {
        givenSpot()
        val ana = firebase.personCalled("Ana")
        ana.checkAt(deadline + Duration.ofMinutes(1))
        ana.checkAt(deadline + Duration.ofMinutes(16))
        assertEquals(emptyList<String>(), titles())
    }

    @Test
    fun withAlertsOffItStaysQuietAlsoAfterTurningThemOn() = runForReal {
        val ana = givenAnaHeard(wantsNotifications = false)
        ana.checkAt(deadline + Duration.ofMinutes(1))
        firebase.given("users/ana", Profile("Ana", "ana@example.com", createdAt = now.saved()))
        ana.checkAt(deadline + Duration.ofMinutes(16))
        assertEquals(emptyList<String>(), titles())
    }

    @Test
    fun aRemovedEventHasNoSpotsToLose() = runForReal {
        val ana = givenAnaHeard()
        phonesList.cancelAll()
        givenSpot(event = swim.copy(removed = true))
        ana.checkAt(deadline + Duration.ofMinutes(1))
        assertEquals(emptyList<String>(), titles())
    }
}
