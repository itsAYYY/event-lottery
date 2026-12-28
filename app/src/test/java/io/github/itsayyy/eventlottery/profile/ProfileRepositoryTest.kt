package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.AlertRepository
import io.github.itsayyy.eventlottery.alerts.InviteRepository
import io.github.itsayyy.eventlottery.alerts.PeopleSearch
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.draw.entryOf
import io.github.itsayyy.eventlottery.draw.savedEntry
import io.github.itsayyy.eventlottery.draw.savedEvent
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.LeaveResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.OfflinePhone
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProfileRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    @get:Rule
    val folder = TemporaryFolder()

    private val details = Details("Ana", "ana@example.com", "+1 780 555 0100")

    private suspend fun <T> Flow<Live<T>>.value(): T = filterIsInstance<Live.Here<T>>().first().value

    private fun PretendFirebase.Phone.profile() = ProfileRepository(database, account, DraftStore(folder.root))

    private suspend fun PretendFirebase.Phone.find(typed: String) =
        (InviteRepository(database, account).findPeople(typed) as PeopleSearch.Found).people

    @Test
    fun aNewPersonHasNoProfile() = runForReal {
        assertEquals(null, firebase.phoneOf("ana").profile().myProfile().value())
    }

    @Test
    fun savingKeepsWhatTheyTyped() = runForReal {
        val ana = firebase.phoneOf("ana")
        assertEquals(Saving.Done, ana.profile().save(details))
        val saved = checkNotNull(ana.profile().myProfile().value())
        assertEquals(Profile("Ana", "ana@example.com", "+17805550100"), saved.copy(createdAt = null))
        assertNotNull(saved.createdAt)
    }

    @Test
    fun aPhoneNumberIsOptional() = runForReal {
        val ana = firebase.phoneOf("ana")
        assertEquals(Saving.Done, ana.profile().save(details.copy(phone = "")))
        assertEquals(null, ana.profile().myProfile().value()?.phone)
    }

    @Test
    fun namesWithAccentsAndInOtherAlphabetsCanBeFound() = runForReal {
        assertEquals(Saving.Done, firebase.phoneOf("eva").profile().save(Details("Éva Šimková", "eva@example.com")))
        assertEquals(Saving.Done, firebase.phoneOf("aisha").profile().save(Details("عائشة", "aisha@example.com")))
        val olga = firebase.phoneOf("olga")
        assertEquals(listOf(Person("eva", "Éva Šimková")), olga.find("ÉVA ŠIMKOVÁ"))
        assertEquals(listOf(Person("aisha", "عائشة")), olga.find("عائشة"))
    }

    @Test
    fun organizersCanFindSomeoneAsSoonAsTheySave() = runForReal {
        firebase.phoneOf("ana").profile().save(details)
        val olga = firebase.phoneOf("olga")
        val found = listOf(Person("ana", "Ana"))
        assertEquals(found, olga.find("ANA"))
        assertEquals(found, olga.find("ana@example.com"))
        assertEquals(found, olga.find("780 555 0100"))
    }

    // Changing it later

    @Test
    fun changesReplaceTheOldDetails() = runForReal {
        val ana = firebase.phoneOf("ana")
        ana.profile().save(details)
        val joinedOn = ana.profile().myProfile().value()?.createdAt
        AlertRepository(ana.database, ana.account).setWantsNotifications(false)

        assertEquals(Saving.Done, ana.profile().save(Details("Ana Osei", "osei@example.com")))

        val expected = Profile("Ana Osei", "osei@example.com", null, wantsNotifications = false, createdAt = joinedOn)
        assertEquals(expected, ana.profile().myProfile().value())
    }

    @Test
    fun nobodyIsFoundByTheirOldDetails() = runForReal {
        val ana = firebase.phoneOf("ana")
        ana.profile().save(details)
        ana.profile().save(Details("Ana Osei", "osei@example.com"))
        val olga = firebase.phoneOf("olga")
        assertEquals(emptyList<Person>(), olga.find("Ana"))
        assertEquals(emptyList<Person>(), olga.find("ana@example.com"))
        assertEquals(emptyList<Person>(), olga.find("780 555 0100"))
        assertEquals(listOf(Person("ana", "Ana Osei")), olga.find("osei@example.com"))
    }

    @Test
    fun drawsFollowANewNameAndEmailAndStayJoined() = runForReal {
        firebase.given("events/swim", openEvent().copy(waitingCount = 1))
        firebase.given("events/swim/entries/ana", entryOf("Ana"))
        val ana = firebase.phoneOf("ana")
        ana.profile().save(details)

        assertEquals(Saving.Done, ana.profile().save(details.copy(name = "Ana Osei", email = "osei@example.com")))

        val entry = ana.database.savedEntry("ana")
        assertEquals("Ana Osei" to "osei@example.com", entry.name to entry.email)
        assertEquals(LeaveResult.Left, EntryRepository(ana.database, ana.account).leave("swim"))
    }

    @Test
    fun theirOwnEventsFollowANewName() = runForReal {
        val olga = firebase.phoneOf("olga")
        olga.profile().save(Details("Olga", "olga@example.com"))
        firebase.given("events/swim", openEvent())
        firebase.given("events/chess", openEvent("chess").copy(ownerId = "omar", ownerName = "Omar", organizerIds = listOf("omar", "olga")))

        assertEquals(Saving.Done, olga.profile().save(Details("Olga Petrova", "olga@example.com")))

        assertEquals("Olga Petrova", olga.database.savedEvent().ownerName)
        val organizedWithOmar = olga.database.events.document("chess").get().await()
        assertEquals("Omar", organizedWithOmar.getString("ownerName"))
    }

    @Test
    fun aNewNameReachesFortyDrawsAndEventsAtOnce() = runForReal {
        val ana = firebase.phoneOf("ana")
        ana.profile().save(details)
        repeat(40) {
            firebase.given("events/swim$it", openEvent("swim$it").copy(waitingCount = 1))
            firebase.given("events/swim$it/entries/ana", entryOf("Ana").copy(eventId = "swim$it"))
            firebase.given("events/ana$it", openEvent("ana$it").copy(ownerId = "ana", ownerName = "Ana", organizerIds = listOf("ana")))
        }

        assertEquals(Saving.Done, ana.profile().save(details.copy(name = "Ana Osei")))

        val names = ana.database.entriesOf("ana").get().await().map { it.getString("name") } +
            ana.database.eventsOrganizedBy("ana").get().await().map { it.getString("ownerName") }
        assertEquals(List(80) { "Ana Osei" }, names)
    }

    @Test
    fun unfinishedDetailsAreNeverSent() {
        assertThrows(IllegalArgumentException::class.java) {
            runForReal { firebase.phoneOf("ana").profile().save(details.copy(name = "")) }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
class ProfileWithoutConnectionTest {
    @get:Rule
    val phone = OfflinePhone()

    @get:Rule
    val folder = TemporaryFolder()

    private fun profiles() = ProfileRepository(phone.database, phone.account, DraftStore(folder.root))

    @Test
    fun savingSaysThereIsNoConnection() = runForReal {
        val result = profiles().save(Details("Ana", "ana@example.com"))
        assertEquals(Saving.Failed(Saving.Reason.NoConnection), result)
    }

    @Test
    fun deletingSaysThereIsNoConnectionAndKeepsTheId() = runForReal {
        assertEquals(AccountResult.Problem.NoConnection, profiles().delete())
        assertEquals("olga", phone.account.userId.first())
    }
}
