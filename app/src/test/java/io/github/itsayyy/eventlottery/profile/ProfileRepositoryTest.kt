package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.InviteRepository
import io.github.itsayyy.eventlottery.alerts.PeopleSearch
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.organizing.OfflinePhone
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProfileRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val details = Details("Ana", "ana@example.com", "+1 780 555 0100")

    private suspend fun <T> Flow<Live<T>>.value(): T = filterIsInstance<Live.Here<T>>().first().value

    private fun PretendFirebase.Phone.profile() = ProfileRepository(database, account)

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

    @Test
    fun savingSaysThereIsNoConnection() = runForReal {
        val result = ProfileRepository(phone.database, phone.account).save(Details("Ana", "ana@example.com"))
        assertEquals(Saving.Failed(Saving.Reason.NoConnection), result)
    }
}
