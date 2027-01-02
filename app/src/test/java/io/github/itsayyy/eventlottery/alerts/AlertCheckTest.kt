package io.github.itsayyy.eventlottery.alerts

import android.app.Notification
import android.app.NotificationManager
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.ALERTS_LINK
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** What shows up on the phone while the app is closed, with the real database and the phone's real list. */
@RunWith(RobolectricTestRunner::class)
class AlertCheckTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val context = RuntimeEnvironment.getApplication()
    private val phonesList = context.getSystemService(NotificationManager::class.java)

    private suspend fun PretendFirebase.Phone.check() =
        AlertCheck(
            database,
            account,
            CheckMemory(context),
            PhoneNotifications(context),
            NudgeRepository(database, account, RemovedNudges(context), zone = ZoneOffset.UTC),
        ).run()

    private fun shown(): List<Notification> = shadowOf(phonesList).allNotifications

    private val Notification.title get() = extras.getString(Notification.EXTRA_TITLE)
    private val Notification.words get() = extras.getString(Notification.EXTRA_TEXT)

    private fun alert(id: String, kind: AlertKind = AlertKind.MESSAGE, minutesAgo: Long = 1, eventId: String = "swim") =
        Alert(id, kind, eventId, "Learn to swim", "Bring a towel.", id, (now - Duration.ofMinutes(minutesAgo)).saved())

    private fun givenAlert(alert: Alert, person: String = "ana") = firebase.given("users/$person/alerts/${alert.id}", alert)

    @Test
    fun aNewMessageShowsUpWithItsEventAndText() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.check()
        givenAlert(alert("one"))
        ana.check()
        assertEquals("Learn to swim", shown().single().title)
        assertEquals("Bring a towel.", shown().single().words)
    }

    @Test
    fun anAlertShowsUpOnlyOnce() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.check()
        givenAlert(alert("one"))
        ana.check()
        phonesList.cancelAll()
        ana.check()
        assertEquals(0, shown().size)
    }

    @Test
    fun everyAlertSinceTheLastCheckShowsUp() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.check()
        givenAlert(alert("one", minutesAgo = 9))
        givenAlert(alert("two", minutesAgo = 5))
        ana.check()
        givenAlert(alert("three", minutesAgo = 1))
        ana.check()
        assertEquals(3, shown().size)
    }

    @Test
    fun beingPickedLooksExactlyLikeNotBeingPicked() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.check()
        givenAlert(alert("won", AlertKind.CHOSEN, minutesAgo = 2))
        givenAlert(alert("lost", AlertKind.NOT_CHOSEN, minutesAgo = 1, eventId = "another"))
        ana.check()
        val expected = "The names are drawn" to "Learn to swim. Your card is waiting for you."
        assertEquals(listOf(expected, expected), shown().map { it.title to it.words })
    }

    @Test
    fun invitesSayWhatTheyAreFor() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.check()
        givenAlert(alert("join", AlertKind.WAITING_LIST_INVITE, minutesAgo = 2))
        givenAlert(alert("help", AlertKind.CO_ORGANIZER_INVITE, minutesAgo = 1))
        ana.check()
        assertEquals(setOf("You're invited to Learn to swim", "Become a co-organizer of Learn to swim?"), shown().map { it.title }.toSet())
    }

    @Test
    fun handingOverAndTakingDownSayWhatHappened() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.check()
        givenAlert(alert("over", AlertKind.HANDOVER, minutesAgo = 3))
        givenAlert(alert("refused", AlertKind.HANDOVER_REFUSED, minutesAgo = 2))
        givenAlert(alert("down", AlertKind.EVENT_REMOVED, minutesAgo = 1))
        ana.check()
        val titles = setOf("Want to take over Learn to swim?", "Learn to swim", "Learn to swim was removed")
        assertEquals(titles, shown().map { it.title }.toSet())
    }

    @Test
    fun tappingOneOpensItsEvent() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.check()
        givenAlert(alert("one"))
        ana.check()
        assertEquals(eventLink("swim"), shadowOf(shown().single().contentIntent).savedIntent.dataString)
    }

    /** Answers to these are in the list of alerts, not on the event's page. */
    @Test
    fun tappingAnInviteOpensTheAlerts() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.check()
        givenAlert(alert("help", AlertKind.CO_ORGANIZER_INVITE))
        ana.check()
        assertEquals(ALERTS_LINK, shadowOf(shown().single().contentIntent).savedIntent.dataString)
    }

    private fun givenClosedEvent(people: Int) {
        val closed = swim.copy(registrationClosesAt = (now - Duration.ofHours(1)).saved(), waitingCount = people)
        firebase.given("events/swim", closed)
    }

    @Test
    fun organizersHearOnceThatTheyCanDraw() = runForReal {
        givenClosedEvent(people = 12)
        val olga = firebase.personCalled("Olga")
        olga.check()
        assertEquals("It's time to draw the names", shown().single().title)
        assertEquals("Learn to swim. Joining has closed, and 12 people are waiting.", shown().single().words)
        assertEquals(ALERTS_LINK, shadowOf(shown().single().contentIntent).savedIntent.dataString)

        phonesList.cancelAll()
        olga.check()
        assertEquals("the next time", 0, shown().size)
    }

    @Test
    fun aRemovedNudgeNeverReachesThePhone() = runForReal {
        givenClosedEvent(people = 1)
        val olga = firebase.personCalled("Olga")
        val nudges = NudgeRepository(olga.database, olga.account, RemovedNudges(context), zone = ZoneOffset.UTC)
        RemovedNudges(context).add(nudges.nudgesNow())
        olga.check()
        assertEquals(0, shown().size)
    }

    @Test
    fun aNewPhoneStaysQuietAboutOldAlerts() = runForReal {
        givenAlert(alert("old", minutesAgo = 60))
        val ana = firebase.personCalled("Ana")
        ana.check()
        ana.check()
        assertEquals(0, shown().size)
    }

    @Test
    fun anAlertThatWasReadInTheAppStaysQuiet() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.check()
        givenAlert(alert("one").copy(readAt = now.saved()))
        ana.check()
        assertEquals(0, shown().size)
    }

    @Test
    fun turningNotificationsBackOnDoesNotBringTheMissedOnes() = runForReal {
        val ana = firebase.personCalled("Ana", wantsNotifications = false)
        ana.check()
        givenAlert(alert("missed", minutesAgo = 5))
        ana.check()
        assertEquals("while they're off", 0, shown().size)

        firebase.given("users/ana", Profile("Ana", "ana@example.com", createdAt = now.saved()))
        givenAlert(alert("new", minutesAgo = 1))
        ana.check()
        assertEquals("after turning them on", 1, shown().size)
    }

    @Test
    fun nothingShowsUpWhenThePhoneDoesNotAllowIt() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.check()
        givenAlert(alert("one"))
        shadowOf(phonesList).setNotificationsEnabled(false)
        ana.check()
        assertEquals(0, shown().size)
    }

    @Test
    fun twoPeopleOnOnePhoneEachHearTheirOwn() = runForReal {
        val ana = firebase.personCalled("Ana")
        val ben = firebase.personCalled("Ben")
        ana.check()
        ben.check()
        givenAlert(alert("for-ana", minutesAgo = 1), "ana")
        ana.check()
        phonesList.cancelAll()
        givenAlert(alert("for-ben", minutesAgo = 5), "ben")
        ben.check()
        assertEquals(1, shown().size)
    }
}
