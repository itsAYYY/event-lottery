package io.github.itsayyy.eventlottery.admin

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.draw.daysAgo
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.JoinResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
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
}
