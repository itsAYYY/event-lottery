package io.github.itsayyy.eventlottery.admin

import com.google.firebase.firestore.Source
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.MessageRepository
import io.github.itsayyy.eventlottery.alerts.Sending
import io.github.itsayyy.eventlottery.alerts.personCalled
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.draw.closedEvent
import io.github.itsayyy.eventlottery.draw.daysAgo
import io.github.itsayyy.eventlottery.draw.entryOf
import io.github.itsayyy.eventlottery.draw.savedEvent
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.JoinResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.runForReal
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Amir is an admin. Olga organizes the swimming lessons. */
@RunWith(RobolectricTestRunner::class)
class AdminRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private suspend fun amir(): AdminRepository {
        firebase.given("admins/amir", emptyMap<String, Any>())
        return firebase.phoneOf("amir").let { AdminRepository(it.database, it.account) }
    }

    private suspend fun <T> Flow<Live<T>>.value(): T = (first { it is Live.Here } as Live.Here).value

    @Test
    fun onlyPeopleOnTheListAreAdmins() = runForReal {
        assertEquals(true, amir().isAdmin().value())
        val ana = firebase.phoneOf("ana")
        assertEquals(false, AdminRepository(ana.database, ana.account).isAdmin().value())
    }

    @Test
    fun anAdminCanAlsoJoinLikeEveryoneElse() = runForReal {
        firebase.given("events/swim", openEvent(now = Instant.now()))
        firebase.given("users/omar", Profile("Omar", "omar@example.com", createdAt = daysAgo(9)))
        firebase.given("admins/omar", emptyMap<String, Any>())
        val omar = firebase.phoneOf("omar")
        assertEquals(JoinResult.Joined, EntryRepository(omar.database, omar.account).join("swim"))
    }

    @Test
    fun theNewestEventsComeFirstAlsoPrivateAndRemovedOnes() = runForReal {
        firebase.given("events/swim", openEvent("swim").copy(createdAt = daysAgo(3)))
        firebase.given("events/chess", openEvent("chess").copy(createdAt = daysAgo(1), inviteOnly = true))
        firebase.given("events/choir", openEvent("choir").copy(createdAt = daysAgo(2), removed = true))
        val events = amir()
        assertEquals(listOf("chess", "choir", "swim"), events.events(atMost = 10).value().map { it.id })
        assertEquals(listOf("chess", "choir"), events.events(atMost = 2).value().map { it.id })
    }

    @Test
    fun nobodyElseCanLookThroughEverything() = runForReal {
        firebase.given("events/chess", openEvent("chess").copy(inviteOnly = true))
        val ana = firebase.phoneOf("ana")
        val found = AdminRepository(ana.database, ana.account).events(atMost = 10).first { it != Live.Loading }
        assertEquals(Live.Failed(Problem.NotAllowed), found)
    }

    @Test
    fun aRemovedEventIsGoneForEveryoneWhoDidNotJoin() = runForReal {
        firebase.given("events/swim", openEvent().copy(waitingCount = 1))
        firebase.given("events/swim/entries/ana", entryOf("Ana"))
        assertEquals(Saving.Done, amir().removeEvent("swim"))

        val ben = firebase.phoneOf("ben").database
        assertEquals(0, ben.publicEvents().get(Source.SERVER).await().size())
        assertTrue(firebase.phoneOf("ana").database.savedEvent().removed)
    }

    @Test
    fun nobodyElseCanRemoveAnEvent() = runForReal {
        firebase.given("events/swim", openEvent())
        val ana = firebase.phoneOf("ana")
        val result = AdminRepository(ana.database, ana.account).removeEvent("swim")
        assertEquals(Saving.Failed(Saving.Reason.SomethingElse), result)
        assertFalse(ana.database.savedEvent().removed)
    }

    @Test
    fun peopleAreListedByName() = runForReal {
        val ben = Profile("Ben", "ben@example.com", "+17805550100", createdAt = daysAgo(2))
        val ana = Profile("Ana", "ana@example.com", createdAt = daysAgo(1))
        firebase.given("users/ben", ben)
        firebase.given("users/ana", ana)
        assertEquals(listOf(Member("ana", ana), Member("ben", ben)), amir().people(atMost = 10).value())
    }

    @Test
    fun aRemovedPersonLosesTheirProfileAndTheirPlaces() = runForReal {
        val ana = firebase.personCalled("Ana")
        firebase.given("events/swim", openEvent().copy(waitingCount = 2))
        firebase.given("events/swim/entries/ana", entryOf("Ana"))
        firebase.given("events/swim/entries/ben", entryOf("Ben"))
        firebase.given("events/swim/comments/hers", Comment(authorId = "ana", authorName = "Ana", text = "Hello"))

        val amir = amir()
        assertEquals(Saving.Done, amir.removePerson("ana"))

        assertEquals(emptyList<Member>(), amir.people(atMost = 10).value())
        assertEquals(1, ana.database.savedEvent().waitingCount)
        assertEquals(0, ana.database.comments("swim").get(Source.SERVER).await().size())
        assertFalse(ana.database.users.document("ana").get(Source.SERVER).await().exists())
    }

    @Test
    fun nobodyElseCanRemoveSomeone() = runForReal {
        firebase.personCalled("Ana")
        val ben = firebase.phoneOf("ben")
        val result = AdminRepository(ben.database, ben.account).removePerson("ana")
        assertEquals(Saving.Failed(Saving.Reason.SomethingElse), result)
        assertEquals(1, amir().people(atMost = 10).value().size)
    }

    @Test
    fun removingAnOrganizerTakesTheirEventsDown() = runForReal {
        val ana = firebase.personCalled("Ana")
        firebase.given("events/chess", openEvent("chess").copy(ownerId = "ana", ownerName = "Ana", organizerIds = listOf("ana")))
        firebase.given("events/swim", openEvent().copy(organizerIds = listOf("olga", "ana")))

        val amir = amir()
        assertEquals(Saving.Done, amir.removePerson("ana"))

        val events = amir.events(atMost = 10).value().associateBy { it.id }
        assertTrue("her own event", events.getValue("chess").removed)
        assertFalse("the one she helped with", events.getValue("swim").removed)
        assertEquals(listOf("olga"), events.getValue("swim").organizerIds)
        assertFalse(ana.database.users.document("ana").get(Source.SERVER).await().exists())
    }

    private fun givenPoster(eventId: String, background: String) = firebase.given(
        "posters/$eventId",
        // A pretend picture, because the test's own way of saving documents can't write one.
        mapOf(
            "eventId" to eventId, "zoom" to 1, "x" to 0, "y" to 0, "background" to background, "corners" to true,
            "updatedAt" to daysAgo(1),
        ),
    )

    @Test
    fun removingTheLastOrganizerTakesAnEventWithoutAnOwnerDown() = runForReal {
        firebase.personCalled("Ana")
        firebase.given("events/swim", openEvent().copy(ownerId = "gone", organizerIds = listOf("ana")))
        val amir = amir()
        assertEquals(Saving.Done, amir.removePerson("ana"))
        assertTrue(amir.events(atMost = 10).value().single().removed)
    }

    @Test
    fun postersAreListedWithTheNewestEventFirst() = runForReal {
        firebase.given("events/swim", openEvent("swim").copy(createdAt = daysAgo(3), hasPoster = true))
        firebase.given("events/chess", openEvent("chess").copy(createdAt = daysAgo(1), hasPoster = true, inviteOnly = true))
        firebase.given("events/choir", openEvent("choir").copy(createdAt = daysAgo(2)))
        givenPoster("chess", background = "#E8502A")

        val amir = amir()
        assertEquals(listOf("chess", "swim"), amir.eventsWithPosters(atMost = 10).value().map { it.id })
        assertEquals("#E8502A", amir.poster("chess").value()?.background)
    }

    @Test
    fun aRemovedPosterLeavesTheEventAsItWas() = runForReal {
        val before = openEvent().copy(hasPoster = true)
        firebase.given("events/swim", before)
        givenPoster("swim", background = "#E8502A")

        val amir = amir()
        assertEquals(Saving.Done, amir.removePoster("swim"))

        assertEquals(emptyList<Event>(), amir.eventsWithPosters(atMost = 10).value())
        assertEquals(null, amir.poster("swim").value())
        assertEquals(before.copy(hasPoster = false), firebase.phoneOf("olga").database.savedEvent())
    }

    @Test
    fun commentsFromEveryEventCanBeReadAndRemoved() = runForReal {
        firebase.given("events/swim", openEvent("swim"))
        firebase.given("events/chess", openEvent("chess").copy(inviteOnly = true))
        firebase.given("events/swim/comments/one", Comment(authorId = "ana", authorName = "Ana", text = "Rude", createdAt = daysAgo(2)))
        firebase.given("events/chess/comments/two", Comment(authorId = "ben", authorName = "Ben", text = "Fine", createdAt = daysAgo(1)))

        val amir = amir()
        val comments = amir.comments(atMost = 10).value()
        assertEquals(listOf("chess" to "Fine", "swim" to "Rude"), comments.map { it.eventId to it.comment.text })

        assertEquals(Saving.Done, amir.removeComment(comments.last()))
        assertEquals(listOf("Fine"), amir.comments(atMost = 10).value().map { it.comment.text })
    }

    @Test
    fun theLogHasEveryKindOfMessage() = runForReal {
        val olga = firebase.personCalled("Olga")
        firebase.given("events/swim", closedEvent(waitingCount = 1, takenSpots = 1).copy(drawnAt = daysAgo(1)))
        firebase.given("events/swim/entries/ana", entryOf("Ana", EntryStatus.SELECTED).copy(selectedAt = daysAgo(1)))
        firebase.given("events/swim/entries/ben", entryOf("Ben"))
        val messages = MessageRepository(olga.database, olga.account)
        assertEquals(Sending.Sent(1), messages.tellChosen("swim", listOf("ana"), "You got a spot."))
        assertEquals(Sending.Sent(1), messages.tellNotChosen("swim", "Not this time."))
        assertEquals(Sending.Sent(1), messages.messageWaitingList("swim", "Bring a towel."))

        val log = amir().messageLog(atMost = 10).value()

        assertEquals(listOf(AlertKind.MESSAGE, AlertKind.NOT_CHOSEN, AlertKind.CHOSEN), log.map { it.kind })
        assertEquals("Olga" to "Learn to swim", log.first().senderName to log.first().eventName)
    }
}
