package io.github.itsayyy.eventlottery.profile

import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.InviteRepository
import io.github.itsayyy.eventlottery.alerts.PeopleSearch
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.draw.DrawOutcome
import io.github.itsayyy.eventlottery.draw.DrawRepository
import io.github.itsayyy.eventlottery.draw.closedEvent
import io.github.itsayyy.eventlottery.draw.daysAgo
import io.github.itsayyy.eventlottery.draw.entryOf
import io.github.itsayyy.eventlottery.draw.given
import io.github.itsayyy.eventlottery.draw.savedEvent
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Ana deletes her profile. */
@RunWith(RobolectricTestRunner::class)
class PersonRemoverTest {
    @get:Rule
    val firebase = PretendFirebase()

    @get:Rule
    val folder = TemporaryFolder()

    private suspend fun anasPhone(): PretendFirebase.Phone {
        val ana = firebase.phoneOf("ana")
        val saved = ProfileRepository(ana.database, ana.account, DraftStore(folder.root)).save(Details("Ana", "ana@example.com", "780 555 0100"))
        assertEquals(Saving.Done, saved)
        return ana
    }

    private suspend fun Query.howMany() = get(Source.SERVER).await().size()

    @Test
    fun aDeletedPersonCanNoLongerWin() = runForReal {
        val ana = anasPhone()
        firebase.given(closedEvent(waitingCount = 1))
        firebase.given(entryOf("Ana"))

        PersonRemover(ana.database).remove("ana")

        val olga = firebase.phoneOf("olga")
        assertEquals(0, olga.database.savedEvent().waitingCount)
        assertEquals(DrawOutcome.NobodyWaiting, DrawRepository(olga.database).drawNames("swim"))
    }

    @Test
    fun theirSpotIsFreeForSomeoneElse() = runForReal {
        val ana = anasPhone()
        firebase.given(closedEvent(spots = 1, waitingCount = 1, takenSpots = 1).copy(drawnAt = daysAgo(1)))
        firebase.given(entryOf("Ana", EntryStatus.ENROLLED).copy(selectedAt = daysAgo(1), answeredAt = daysAgo(0)))
        firebase.given(entryOf("Ben"))

        PersonRemover(ana.database).remove("ana")

        val drawn = DrawRepository(firebase.phoneOf("olga").database).drawNames("swim") as DrawOutcome.Drawn
        assertEquals(listOf("ben"), drawn.picked.map { it.userId })
    }

    @Test
    fun aSpotTheyAlreadyLostIsNotCountedTwice() = runForReal {
        val ana = anasPhone()
        firebase.given(closedEvent(spots = 2, takenSpots = 1).copy(drawnAt = daysAgo(1)))
        firebase.given(entryOf("Ana", EntryStatus.CANCELLED).copy(selectedAt = daysAgo(1), cancelledBy = CancelledBy.ORGANIZER))
        PersonRemover(ana.database).remove("ana")
        assertEquals(1, firebase.phoneOf("olga").database.savedEvent().takenSpots)
    }

    @Test
    fun theirEventsAreRemovedAndTheOnesTheyHelpWithGoOn() = runForReal {
        val ana = anasPhone()
        firebase.given("events/chess", openEvent("chess").copy(ownerId = "ana", ownerName = "Ana", organizerIds = listOf("ana", "olga")))
        firebase.given("events/swim", openEvent().copy(organizerIds = listOf("olga", "ana", "omar")))

        PersonRemover(ana.database).remove("ana")

        val olga = firebase.phoneOf("olga").database
        val chess = olga.events.document("chess").get(Source.SERVER).await().toObject(Event::class.java)!!
        assertTrue(chess.removed)
        val swim = olga.savedEvent()
        assertFalse(swim.removed)
        assertEquals(listOf("olga", "omar"), swim.organizerIds)
    }

    @Test
    fun nothingElseAboutThemStays() = runForReal {
        val ana = anasPhone()
        firebase.given("events/swim", openEvent())
        firebase.given("events/swim/invites/ana", Invite("ana", "swim", "Learn to swim", "Ana", status = InviteStatus.DECLINED, invitedBy = "olga"))
        firebase.given("events/swim/comments/hers", Comment(authorId = "ana", authorName = "Ana", text = "Is parking free?"))
        firebase.given("events/swim/comments/his", Comment(authorId = "ben", authorName = "Ben", text = "Yes!"))
        firebase.given("users/ana/alerts/one", Alert(eventId = "swim", eventName = "Learn to swim", text = "See you there.", logId = "one"))

        PersonRemover(ana.database).remove("ana")

        val database = ana.database
        assertEquals(0, database.invitesOf("ana").howMany())
        assertEquals(0, database.commentsBy("ana").howMany())
        assertEquals(0, database.alerts("ana").howMany())
        assertEquals("other people's comments stay", 1, database.comments("swim").howMany())
        assertFalse(database.users.document("ana").get(Source.SERVER).await().exists())
        val olga = firebase.phoneOf("olga")
        val found = InviteRepository(olga.database, olga.account).findPeople("780 555 0100") as PeopleSearch.Found
        assertEquals(emptyList<Person>(), found.people)
    }

    @Test
    fun commentsOnThirtyEventsGoAtOnce() = runForReal {
        val ana = anasPhone()
        repeat(30) {
            firebase.given("events/swim$it", openEvent("swim$it"))
            firebase.given("events/swim$it/comments/hers", Comment(authorId = "ana", authorName = "Ana", text = "Hello"))
        }
        PersonRemover(ana.database).remove("ana")
        assertEquals(0, ana.database.commentsBy("ana").howMany())
    }

    @Test
    fun doingItAgainFinishesWhatIsLeft() = runForReal {
        val ana = anasPhone()
        PersonRemover(ana.database).remove("ana")
        firebase.given("events/swim", openEvent().copy(waitingCount = 1))
        firebase.given("events/swim/entries/ana", entryOf("Ana"))
        PersonRemover(ana.database).remove("ana")
        assertEquals(0, ana.database.savedEvent().waitingCount)
    }
}
