package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.runForReal
import kotlin.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Sending with the real database code and the real rules. */
@RunWith(RobolectricTestRunner::class)
class MessageRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    @Before
    fun anEvent() = firebase.given("events/swim", swim)

    private val PretendFirebase.Phone.messages get() = MessageRepository(database, account)

    @Test
    fun aMessageReachesThePersonWithItsEventAndText() = runForReal {
        firebase.givenEntry("Ana")
        val olga = firebase.personCalled("Olga")
        assertEquals(Sending.Sent(1), olga.messages.messageWaitingList("swim", " Bring a towel. "))
        val alert = firebase.phoneOf("ana").myAlerts().single()
        assertNotNull(alert.sentAt)
        val expected = Alert(alert.id, AlertKind.MESSAGE, "swim", "Learn to swim", "Bring a towel.", alert.logId, alert.sentAt)
        assertEquals(expected, alert)
    }

    @Test
    fun everyMessageGetsOneLineInTheLog() = runForReal {
        firebase.givenEntry("Ana")
        firebase.givenEntry("Ben")
        val olga = firebase.personCalled("Olga")
        olga.messages.messageWaitingList("swim", "Bring a towel.")
        val line = olga.myLogLines().single()
        val expected = AlertLogLine(
            line.id, "swim", "Learn to swim", "olga", "Olga", AlertKind.MESSAGE, Audience.WAITING,
            "Bring a towel.", recipients = 2, sentAt = line.sentAt,
        )
        assertEquals(expected, line)
    }

    @Test
    fun aMessageToTheWaitingListSkipsEveryoneElse() = runForReal {
        firebase.givenEntry("Ana")
        firebase.givenEntry("Ben", EntryStatus.SELECTED)
        firebase.givenEntry("Cara", EntryStatus.ENROLLED)
        firebase.givenEntry("Dev", EntryStatus.CANCELLED)
        assertEquals(Sending.Sent(1), firebase.personCalled("Olga").messages.messageWaitingList("swim", "Hi"))
        assertEquals(1, firebase.phoneOf("ana").myAlerts().size)
    }

    @Test
    fun aMessageToSelectedPeopleReachesThoseWhoAcceptedToo() = runForReal {
        givenOnePersonOfEachStatus()
        val olga = firebase.personCalled("Olga")
        assertEquals(Sending.Sent(2), olga.messages.messageSelected("swim", "Hi"))
        assertEquals(Audience.SELECTED, olga.myLogLines().single().audience)
        assertEquals(AlertKind.MESSAGE, firebase.phoneOf("ana").myAlerts().single().kind)
        assertEquals(1, firebase.phoneOf("ben").myAlerts().size)
    }

    @Test
    fun aMessageCanGoOnlyToThoseWhoAccepted() = runForReal {
        givenOnePersonOfEachStatus()
        assertEquals(Sending.Sent(1), firebase.personCalled("Olga").messages.messageSelected("swim", "Hi", PickedPeople.Accepted))
        assertEquals(1, firebase.phoneOf("ben").myAlerts().size)
    }

    @Test
    fun aMessageCanGoOnlyToThoseWhoHaveNotAnswered() = runForReal {
        givenOnePersonOfEachStatus()
        assertEquals(Sending.Sent(1), firebase.personCalled("Olga").messages.messageSelected("swim", "Hi", PickedPeople.NotAnswered))
        assertEquals(1, firebase.phoneOf("ana").myAlerts().size)
    }

    private fun givenOnePersonOfEachStatus() {
        firebase.givenEntry("Ana", EntryStatus.SELECTED)
        firebase.givenEntry("Ben", EntryStatus.ENROLLED)
        firebase.givenEntry("Cara")
        firebase.givenEntry("Dev", EntryStatus.CANCELLED)
    }

    @Test
    fun aMessageToCancelledPeopleSkipsEveryoneElse() = runForReal {
        firebase.givenEntry("Ana", EntryStatus.CANCELLED)
        firebase.givenEntry("Ben", EntryStatus.SELECTED)
        firebase.givenEntry("Cara")
        val olga = firebase.personCalled("Olga")
        assertEquals(Sending.Sent(1), olga.messages.messageCancelled("swim", "Hi"))
        assertEquals(Audience.CANCELLED, olga.myLogLines().single().audience)
        assertEquals(1, firebase.phoneOf("ana").myAlerts().size)
    }

    @Test
    fun onlyThePeopleWhoWereJustDrawnHearThatTheyWereChosen() = runForReal {
        firebase.givenEntry("Ana", EntryStatus.SELECTED)
        firebase.givenEntry("Ben", EntryStatus.SELECTED)
        val olga = firebase.personCalled("Olga")
        assertEquals(Sending.Sent(1), olga.messages.tellChosen("swim", listOf("ana"), "You got a spot."))
        assertEquals(AlertKind.CHOSEN, firebase.phoneOf("ana").myAlerts().single().kind)
        assertEquals(emptyList<Alert>(), firebase.phoneOf("ben").myAlerts())
        assertEquals(AlertKind.CHOSEN, olga.myLogLines().single().kind)
    }

    @Test
    fun someoneWhoTurnedNotificationsOffIsStillToldTheyWereChosen() = runForReal {
        firebase.givenEntry("Ana", EntryStatus.SELECTED)
        val ana = firebase.personCalled("Ana", wantsNotifications = false)
        firebase.personCalled("Olga").messages.tellChosen("swim", listOf("ana"), "You got a spot.")
        assertEquals("You got a spot.", ana.myAlerts().single().text)
    }

    @Test
    fun onlyPeopleStillWaitingHearThatTheyWereNotChosen() = runForReal {
        firebase.givenEntry("Ana", EntryStatus.SELECTED)
        firebase.givenEntry("Ben")
        val olga = firebase.personCalled("Olga")
        assertEquals(Sending.Sent(1), olga.messages.tellNotChosen("swim", "Not this time."))
        assertEquals(AlertKind.NOT_CHOSEN, firebase.phoneOf("ben").myAlerts().single().kind)
        assertEquals(emptyList<Alert>(), firebase.phoneOf("ana").myAlerts())
        assertEquals(AlertKind.NOT_CHOSEN, olga.myLogLines().single().kind)
    }

    @Test
    fun aLongWaitingListAllHearsIt() = runForReal {
        val names = List(31) { "Person$it" }
        names.forEach { firebase.givenEntry(it) }
        assertEquals(Sending.Sent(31), firebase.personCalled("Olga").messages.messageWaitingList("swim", "Hi"))
        assertEquals(1, firebase.phoneOf("person30").myAlerts().size)
    }

    @Test
    fun someoneWhoJustLeftDoesNotKeepTheMessageFromTheOthers() = runForReal {
        firebase.givenEntry("Ana")
        // A list that still has Zed on it, although his own entry is gone.
        firebase.given("events/swim/entries/old", Entry("zed", "swim", "Zed", "zed@example.com", joinedAt = now.saved()))
        assertEquals(Sending.Sent(1), firebase.personCalled("Olga").messages.messageWaitingList("swim", "Hi"))
        assertEquals(1, firebase.phoneOf("ana").myAlerts().size)
    }

    @Test
    fun anEmptyWaitingListIsReportedAndNotLogged() = runForReal {
        val olga = firebase.personCalled("Olga")
        assertEquals(Sending.NobodyThere, olga.messages.messageWaitingList("swim", "Hi"))
        assertEquals(emptyList<AlertLogLine>(), olga.myLogLines())
    }

    @Test
    fun onlyOrganizersCanSend() = runForReal {
        firebase.givenEntry("Ana")
        val ben = firebase.personCalled("Ben")
        assertEquals(Sending.Failed(Problem.NotAllowed), ben.messages.messageWaitingList("swim", "Hi"))
    }

    @Test
    fun withoutAConnectionNothingIsSent() = runForReal {
        firebase.givenEntry("Ana")
        val olga = firebase.personCalled("Olga")
        olga.database.firestore.disableNetwork().await()
        assertEquals(Sending.Failed(Problem.NoConnection), olga.messages.messageWaitingList("swim", "Hi"))
    }

    @Test
    fun aMessageThatTakesTooLongStillArrives() = runForReal {
        firebase.givenEntry("Ana")
        val olga = firebase.personCalled("Olga")
        val impatient = MessageRepository(olga.database, olga.account, patience = Duration.ZERO)
        assertEquals(Sending.OnItsWay(1), impatient.messageWaitingList("swim", "Hi"))
        val ana = firebase.phoneOf("ana")
        while (ana.myAlerts().isEmpty()) delay(50)
    }
}
