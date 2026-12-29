package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.Source
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.Sending
import io.github.itsayyy.eventlottery.alerts.givenEntry
import io.github.itsayyy.eventlottery.alerts.myAlerts
import io.github.itsayyy.eventlottery.alerts.myLogLines
import io.github.itsayyy.eventlottery.alerts.now
import io.github.itsayyy.eventlottery.alerts.personCalled
import io.github.itsayyy.eventlottery.alerts.swim
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TakeDownRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private fun PretendFirebase.Phone.takeDowns() = TakeDownRepository(database, account)

    private suspend fun PretendFirebase.Phone.isDown() =
        database.events.document("swim").get(Source.SERVER).await().getBoolean("removed")

    @Test
    fun everyoneWhoJoinedHearsAboutIt() = runForReal {
        firebase.given("events/swim", swim)
        listOf("Ana" to EntryStatus.WAITING, "Ben" to EntryStatus.SELECTED, "Cleo" to EntryStatus.ENROLLED, "Dan" to EntryStatus.CANCELLED)
            .forEach { (name, status) -> firebase.givenEntry(name, status) }
        val olga = firebase.personCalled("Olga")

        assertEquals(Sending.Sent(4), olga.takeDowns().takeDown("swim", " The pool is closing. "))

        assertEquals(true, olga.isDown())
        val texts = listOf("ana", "ben", "cleo", "dan").map { firebase.phoneOf(it).myAlerts().single().text }
        assertEquals(List(4) { "The pool is closing." }, texts)
        val line = olga.myLogLines().single()
        assertEquals(Triple(AlertKind.EVENT_REMOVED, Audience.EVERYONE, 4), Triple(line.kind, line.audience, line.recipients))
    }

    @Test
    fun fortyPeopleAllHear() = runForReal {
        firebase.given("events/swim", swim)
        repeat(40) { firebase.givenEntry("Person$it") }
        assertEquals(Sending.Sent(40), firebase.personCalled("Olga").takeDowns().takeDown("swim", "Closed."))
    }

    @Test
    fun anEventNobodyJoinedJustComesDown() = runForReal {
        firebase.given("events/swim", swim)
        val olga = firebase.personCalled("Olga")
        assertEquals(Sending.NobodyThere, olga.takeDowns().takeDown("swim", "Closed."))
        assertEquals(true, olga.isDown())
        assertEquals(0, olga.myLogLines().size)
    }

    @Test
    fun takingItDownTwiceTellsPeopleOnce() = runForReal {
        firebase.given("events/swim", swim)
        firebase.givenEntry("Ana")
        val olga = firebase.personCalled("Olga")
        olga.takeDowns().takeDown("swim", "Closed.")
        assertEquals(Sending.NobodyThere, olga.takeDowns().takeDown("swim", "Closed."))
        assertEquals(1, firebase.phoneOf("ana").myAlerts().size)
    }

    @Test
    fun aCoOrganizerCannotTakeItDown() = runForReal {
        firebase.given("events/swim", swim.copy(organizerIds = listOf("olga", "omar")))
        firebase.givenEntry("Ana")
        val omar = firebase.personCalled("Omar")
        assertEquals(Sending.Failed(Problem.NotAllowed), omar.takeDowns().takeDown("swim", "Closed."))
        assertEquals(false, omar.isDown())
        assertEquals(0, firebase.phoneOf("ana").myAlerts().size)
    }

    @Test
    fun nobodyIsAskedToTakeOverAnEventThatIsGone() = runForReal {
        firebase.given("events/swim", swim.copy(organizerIds = listOf("olga", "omar")))
        firebase.given("handovers/swim", Handover("swim", listOf("omar"), 24, 0, now.saved(), "Can you?", "Nobody.", "one"))
        val olga = firebase.personCalled("Olga")
        olga.takeDowns().takeDown("swim", "Closed.")
        assertFalse(olga.database.handovers.document("swim").get(Source.SERVER).await().exists())
    }
}
