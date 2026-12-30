package io.github.itsayyy.eventlottery.alerts

import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AlertRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val PretendFirebase.Phone.alerts get() = AlertRepository(database, account)

    private fun givenAlert(person: String, id: String, hoursAgo: Long = 1) {
        val sentAt = (now - Duration.ofHours(hoursAgo)).saved()
        firebase.given("users/$person/alerts/$id", Alert(id, AlertKind.MESSAGE, "swim", "Learn to swim", "Hi", id, sentAt))
    }

    /** The first list that [fits]. */
    private suspend fun Flow<Live<List<Alert>>>.firstWhere(fits: (List<Alert>) -> Boolean = { true }): List<Alert> =
        filterIsInstance<Live.Here<List<Alert>>>().first { fits(it.value) }.value

    @Test
    fun theNewestAlertComesFirst() = runForReal {
        givenAlert("ana", "older", hoursAgo = 5)
        givenAlert("ana", "newer", hoursAgo = 1)
        assertEquals(listOf("newer", "older"), firebase.phoneOf("ana").alerts.myAlerts().firstWhere().map(Alert::id))
    }

    @Test
    fun otherPeoplesAlertsStayOut() = runForReal {
        givenAlert("ben", "one")
        assertEquals(emptyList<Alert>(), firebase.phoneOf("ana").alerts.myAlerts().firstWhere())
    }

    @Test
    fun beingChosenShowsUpInTheListByItself() = runForReal {
        firebase.given("events/swim", swim)
        firebase.givenEntry("Ana")
        val olga = firebase.personCalled("Olga")
        val mine = firebase.phoneOf("ana").alerts.myAlerts()
        assertEquals(emptyList<Alert>(), mine.firstWhere())
        MessageRepository(olga.database, olga.account).tellChosen("swim", listOf("ana"), "You got a spot.")
        assertEquals(AlertKind.CHOSEN, mine.firstWhere { it.isNotEmpty() }.single().kind)
    }

    @Test
    fun anAlertThatWasSeenIsSavedAsRead() = runForReal {
        givenAlert("ana", "one")
        val ana = firebase.phoneOf("ana")
        ana.alerts.markAsRead(ana.alerts.myAlerts().firstWhere())
        while (ana.myAlerts().single().readAt == null) delay(50)
    }

    @Test
    fun seeingAnAlertAgainKeepsTheLastTime() = runForReal {
        givenAlert("ana", "one")
        val ana = firebase.phoneOf("ana")
        val firstTime = (now - Duration.ofMinutes(5)).saved()
        val seen = ana.myAlerts().single().copy(readAt = firstTime)
        firebase.given("users/ana/alerts/one", seen)
        ana.alerts.markAsRead(listOf(seen))
        ana.database.firestore.waitForPendingWrites().await()
        assertTrue(checkNotNull(ana.myAlerts().single().readAt) > firstTime)
    }

    @Test
    fun anAlertCanBeSeenWithoutAConnection() = runForReal {
        givenAlert("ana", "one")
        val ana = firebase.phoneOf("ana")
        val alert = ana.alerts.myAlerts().firstWhere().single()
        coroutineScope {
            val openList = launch { ana.alerts.myAlerts().collect() }
            ana.alerts.myAlerts().firstWhere()
            ana.database.firestore.disableNetwork().await()
            ana.alerts.markAsRead(listOf(alert))
            assertNotNull(ana.alerts.myAlerts().firstWhere { it.single().readAt != null }.single().readAt)
            openList.cancel()
        }
    }

    @Test
    fun removedAlertsAreGoneAndTheOthersStay() = runForReal {
        givenAlert("ana", "one")
        givenAlert("ana", "two")
        givenAlert("ana", "three")
        val ana = firebase.phoneOf("ana")
        ana.alerts.remove(ana.myAlerts().filter { it.id != "two" })
        ana.database.firestore.waitForPendingWrites().await()
        assertEquals(listOf("two"), ana.myAlerts().map(Alert::id))
    }

    private suspend fun AlertRepository.wantsThem() = wantsNotifications().filterIsInstance<Live.Here<Boolean>>().first().value

    @Test
    fun notificationsStartOn() = runForReal {
        assertEquals(true, firebase.personCalled("Ana").alerts.wantsThem())
    }

    @Test
    fun turningNotificationsOffIsSavedWithTheProfile() = runForReal {
        val ana = firebase.personCalled("Ana")
        ana.alerts.setWantsNotifications(false)
        ana.database.firestore.waitForPendingWrites().await()
        val saved = ana.database.users.document("ana").get(Source.SERVER).await().toObject<Profile>()
        assertEquals(Profile("Ana", "ana@example.com", wantsNotifications = false, createdAt = saved?.createdAt), saved)
    }

    @Test
    fun notificationsCanBeTurnedOffWithoutAConnection() = runForReal {
        val ana = firebase.personCalled("Ana")
        coroutineScope {
            val openSettings = launch { ana.alerts.wantsNotifications().collect() }
            ana.alerts.wantsThem()
            ana.database.firestore.disableNetwork().await()
            ana.alerts.setWantsNotifications(false)
            assertEquals(false, ana.alerts.wantsThem())
            openSettings.cancel()
        }
    }
}
