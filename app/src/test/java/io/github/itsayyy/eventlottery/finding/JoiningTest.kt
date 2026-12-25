package io.github.itsayyy.eventlottery.finding

import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Joining with the real database code and the real rules. */
@RunWith(RobolectricTestRunner::class)
class JoiningTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val now = Instant.now()
    private val swim = openEvent("swim", now)
    private val riverside = GeoPoint(53.5, -113.5)

    private fun given(event: Event) = firebase.given("events/swim", event)

    /** Someone who filled in their profile. */
    private suspend fun personCalled(name: String): PretendFirebase.Phone {
        val id = name.lowercase()
        firebase.given("users/$id", Profile(name, "$id@example.com", createdAt = now.saved()))
        return firebase.phoneOf(id)
    }

    private val PretendFirebase.Phone.entries get() = EntryRepository(database, account)

    private suspend fun PretendFirebase.Phone.savedEntry() = database.entry("swim", userId).get().await().toObject<Entry>()

    private suspend fun PretendFirebase.Phone.waitingCount() =
        database.events.document("swim").get().await().toObject<Event>()?.waitingCount

    @Test
    fun joiningSavesTheEntryAndCountsIt() = runForReal {
        given(swim)
        val ana = personCalled("Ana")
        assertEquals(JoinResult.Joined, ana.entries.join("swim"))
        val saved = ana.savedEntry()!!
        assertEquals(Entry("ana", "swim", "Ana", "ana@example.com", EntryStatus.WAITING, saved.joinedAt), saved)
        assertNotNull(saved.joinedAt)
        assertEquals(1, ana.waitingCount())
    }

    @Test
    fun joiningTwiceCountsOnce() = runForReal {
        given(swim)
        val ana = personCalled("Ana")
        ana.entries.join("swim")
        assertEquals(JoinResult.AlreadyIn, ana.entries.join("swim"))
        assertEquals(1, ana.waitingCount())
    }

    @Test
    fun onlyOneOfTwoPeopleGetsTheLastPlaceOnTheList() = runForReal {
        given(swim.copy(waitingListLimit = 1))
        val phones = listOf(personCalled("Ana"), personCalled("Ben"))
        val results = coroutineScope { phones.map { async { it.entries.join("swim") } }.awaitAll() }
        assertEquals(setOf(JoinResult.Joined, JoinResult.Full), results.toSet())
        assertEquals(1, phones.first().waitingCount())
    }

    @Test
    fun peopleJoiningAtTheSameMomentAllGetIn() = runForReal {
        given(swim)
        val phones = listOf("Ana", "Ben", "Cara", "Dev").map { personCalled(it) }
        val results = coroutineScope { phones.map { async { it.entries.join("swim") } }.awaitAll() }
        assertEquals(List(4) { JoinResult.Joined }, results)
        assertEquals(4, phones.first().waitingCount())
    }

    @Test
    fun joiningBeforeItOpensIsTurnedDown() = runForReal {
        given(swim.copy(registrationOpensAt = (now + Duration.ofHours(1)).saved()))
        assertEquals(JoinResult.NotOpenYet, personCalled("Ana").entries.join("swim"))
    }

    @Test
    fun joiningAfterItClosedIsTurnedDown() = runForReal {
        given(swim.copy(registrationClosesAt = now.saved()))
        assertEquals(JoinResult.Closed, personCalled("Ana").entries.join("swim"))
    }

    @Test
    fun organizersCannotJoinTheirOwnDraw() = runForReal {
        given(swim)
        assertEquals(JoinResult.OwnEvent, personCalled("Olga").entries.join("swim"))
    }

    @Test
    fun someoneWithoutAProfileIsAskedForOne() = runForReal {
        given(swim)
        assertEquals(JoinResult.NeedsProfile, firebase.phoneOf("ana").entries.join("swim"))
    }

    @Test
    fun anEventThatDoesNotExistCannotBeJoined() = runForReal {
        assertEquals(JoinResult.NoEvent, personCalled("Ana").entries.join("nothing"))
    }

    @Test
    fun aRemovedEventCannotBeJoined() = runForReal {
        given(swim.copy(removed = true))
        assertEquals(JoinResult.NotAllowed, personCalled("Ana").entries.join("swim"))
    }

    @Test
    fun aRemovedEventCannotBeJoinedWithAnInviteEither() = runForReal {
        given(swim.copy(inviteOnly = true, removed = true))
        val accepted = Invite(
            "ana", "swim", swim.name, "Ana",
            status = InviteStatus.ACCEPTED, invitedBy = "olga", invitedAt = now.saved(), answeredAt = now.saved(),
        )
        firebase.given("events/swim/invites/ana", accepted)
        assertEquals(JoinResult.NoEvent, personCalled("Ana").entries.join("swim"))
    }

    @Test
    fun aLocationIsNeededAndSavedWhenTheOrganizerAsks() = runForReal {
        given(swim.copy(needsLocation = true))
        val ana = personCalled("Ana")
        assertEquals(JoinResult.NeedsLocation, ana.entries.join("swim"))
        assertEquals(JoinResult.Joined, ana.entries.join("swim", riverside))
        assertEquals(riverside, ana.savedEntry()?.location)
    }

    @Test
    fun aLocationNobodyAskedForIsNotSaved() = runForReal {
        given(swim)
        val ana = personCalled("Ana")
        assertEquals(JoinResult.Joined, ana.entries.join("swim", riverside))
        assertNull(ana.savedEntry()?.location)
    }

    @Test
    fun aPrivateEventNeedsAnAcceptedInvite() = runForReal {
        given(swim.copy(inviteOnly = true))
        val invite = Invite("ana", "swim", swim.name, "Ana", invitedBy = "olga", invitedAt = now.saved())
        firebase.given("events/swim/invites/ana", invite)
        val ana = personCalled("Ana")
        assertEquals(JoinResult.NeedsInvite, ana.entries.join("swim"))
        firebase.given("events/swim/invites/ana", invite.copy(status = InviteStatus.ACCEPTED, answeredAt = now.saved()))
        assertEquals(JoinResult.Joined, ana.entries.join("swim"))
    }

    @Test
    fun joiningWithoutAConnectionSaysSo() = runForReal {
        val ana = personCalled("Ana")
        val app = FirebaseApp.initializeApp(
            RuntimeEnvironment.getApplication(),
            FirebaseOptions.Builder().setProjectId("demo-offline").setApplicationId("1:1:android:1").setApiKey("demo").build(),
            "offline",
        )
        // Nothing listens on port 1, so this is what a lost connection looks like.
        val offline = FirebaseFirestore.getInstance(app).apply { useEmulator("127.0.0.1", 1) }
        assertEquals(JoinResult.NoConnection, EntryRepository(Database(offline), ana.account).join("swim"))
        app.delete()
    }

    @Test
    fun myEntriesHasOnlyMyOwnWithTheNewestFirst() = runForReal {
        val ana = personCalled("Ana")
        firebase.given("events/chess/entries/ana", Entry("ana", "chess", joinedAt = (now - Duration.ofDays(2)).saved()))
        firebase.given("events/swim/entries/ana", Entry("ana", "swim", joinedAt = (now - Duration.ofDays(1)).saved()))
        firebase.given("events/swim/entries/ben", Entry("ben", "swim", joinedAt = now.saved()))
        val mine = ana.entries.myEntries().first { it is Live.Here } as Live.Here
        assertEquals(listOf("swim", "chess"), mine.value.map(Entry::eventId))
    }
}
