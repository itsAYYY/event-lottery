package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Nudges with the real database code and the real rules. */
@RunWith(RobolectricTestRunner::class)
class NudgeRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val drawnAt = (now - Duration.ofHours(60)).saved()
    private val drawnSwim = swim.copy(drawnAt = drawnAt, takenSpots = 1)

    private fun given(event: Event) {
        firebase.given("events/${event.id}", event)
        val ana = Entry("ana", event.id, "Ana", "ana@example.com", EntryStatus.SELECTED, joinedAt = drawnAt, selectedAt = drawnAt)
        firebase.given("events/${event.id}/entries/ana", ana)
    }

    private val removed = RemovedNudges(RuntimeEnvironment.getApplication())

    private val PretendFirebase.Phone.nudges get() = NudgeRepository(database, account, removed, zone = ZoneOffset.UTC).nudges()

    private suspend fun PretendFirebase.Phone.eventsNudgedAbout(atLeast: Int = 1) =
        nudges.first { it.size >= atLeast }.map { it.event.id }

    @Test
    fun ownersAndCoOrganizersAreNudgedAboutTheirOwnEvents() = runForReal {
        given(drawnSwim.copy(organizerIds = listOf("olga", "omar")))
        given(drawnSwim.copy(id = "chess", ownerId = "omar", organizerIds = listOf("omar")))
        assertEquals(listOf("swim"), firebase.personCalled("Olga").eventsNudgedAbout())
        assertEquals(setOf("swim", "chess"), firebase.personCalled("Omar").eventsNudgedAbout(atLeast = 2).toSet())
    }

    @Test
    fun aRemovedEventNudgesNobody() = runForReal {
        given(drawnSwim.copy(id = "gone", removed = true))
        given(drawnSwim)
        assertEquals(listOf("swim"), firebase.personCalled("Olga").eventsNudgedAbout())
    }

    @Test
    fun aRemovedNudgeStaysAwayUntilUndo() = runForReal {
        given(drawnSwim)
        val olga = firebase.personCalled("Olga")
        val nudge = olga.nudges.first { it.isNotEmpty() }
        removed.add(nudge)
        assertEquals("on this phone, for good", setOf(nudge.single().id), RemovedNudges(RuntimeEnvironment.getApplication()).ids.value)
        given(drawnSwim.copy(id = "chess", name = "Chess"))
        assertEquals(listOf("chess"), olga.eventsNudgedAbout())
        removed.takeOut(nudge)
        assertEquals(setOf("swim", "chess"), olga.eventsNudgedAbout(atLeast = 2).toSet())
    }
}
