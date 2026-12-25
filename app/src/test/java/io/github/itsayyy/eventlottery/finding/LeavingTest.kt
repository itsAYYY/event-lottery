package io.github.itsayyy.eventlottery.finding

import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Leaving with the real database code and the real rules. */
@RunWith(RobolectricTestRunner::class)
class LeavingTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val now = Instant.now()
    private val swim = openEvent("swim", now).copy(waitingCount = 5)
    private val anasEntry = Entry("ana", "swim", "Ana", "ana@example.com", joinedAt = now.saved())

    private suspend fun ana(event: Event = swim, entry: Entry? = anasEntry): PretendFirebase.Phone {
        firebase.given("users/ana", Profile("Ana", "ana@example.com", createdAt = now.saved()))
        firebase.given("events/swim", event)
        entry?.let { firebase.given("events/swim/entries/ana", it) }
        return firebase.phoneOf("ana")
    }

    private val PretendFirebase.Phone.entries get() = EntryRepository(database, account)

    private suspend fun PretendFirebase.Phone.isStillIn() = database.entry("swim", "ana").get().await().exists()

    private suspend fun PretendFirebase.Phone.waitingCount() =
        database.events.document("swim").get().await().toObject<Event>()?.waitingCount

    @Test
    fun leavingRemovesTheEntryAndLowersTheCount() = runForReal {
        val ana = ana()
        assertEquals(LeaveResult.Left, ana.entries.leave("swim"))
        assertFalse(ana.isStillIn())
        assertEquals(4, ana.waitingCount())
    }

    @Test
    fun leavingStillWorksAfterJoiningClosed() = runForReal {
        val ana = ana(swim.copy(registrationClosesAt = (now - Duration.ofHours(1)).saved()))
        assertEquals(LeaveResult.Left, ana.entries.leave("swim"))
    }

    @Test
    fun leavingWithoutBeingInChangesNothing() = runForReal {
        val ana = ana(entry = null)
        assertEquals(LeaveResult.Left, ana.entries.leave("swim"))
        assertEquals(5, ana.waitingCount())
    }

    @Test
    fun someoneWhoWasJustPickedStaysIn() = runForReal {
        val drawn = swim.copy(registrationClosesAt = (now - Duration.ofHours(1)).saved(), drawnAt = now.saved(), takenSpots = 1)
        val ana = ana(drawn, anasEntry.copy(status = EntryStatus.SELECTED, selectedAt = now.saved()))
        assertEquals(LeaveResult.AlreadyPicked, ana.entries.leave("swim"))
        assertTrue(ana.isStillIn())
        assertEquals(5, ana.waitingCount())
    }

    @Test
    fun leavingAndJoiningAgainWorksWhileItIsOpen() = runForReal {
        val ana = ana()
        ana.entries.leave("swim")
        assertEquals(JoinResult.Joined, ana.entries.join("swim"))
        assertEquals(5, ana.waitingCount())
    }
}
