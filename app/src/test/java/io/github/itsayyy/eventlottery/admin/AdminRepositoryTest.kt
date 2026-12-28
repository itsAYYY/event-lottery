package io.github.itsayyy.eventlottery.admin

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.draw.daysAgo
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.JoinResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.runForReal
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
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
}
