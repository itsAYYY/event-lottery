package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.runForReal
import java.time.Instant
import kotlin.random.Random
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DrawRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private suspend fun olga() = firebase.phoneOf("olga").database

    private suspend fun Database.idsOf(status: EntryStatus) =
        entries("swim").get().await().toObjects<Entry>().filter { it.status == status }.map { it.userId }.toSet()

    private fun DrawOutcome.pickedIds() = (this as DrawOutcome.Drawn).picked.map { it.userId }.toSet()

    @Test
    fun picksOnePersonForEverySpot() = runForReal {
        firebase.given(closedEvent(spots = 2, waitingCount = 5))
        firebase.givenWaiting("Ana", "Ben", "Cara", "Dev", "Eli")
        val database = olga()

        val picked = DrawRepository(database).drawNames("swim").pickedIds()

        assertEquals(2, picked.size)
        assertEquals(picked, database.idsOf(EntryStatus.SELECTED))
        assertEquals(3, database.idsOf(EntryStatus.WAITING).size)
    }

    @Test
    fun theEventKeepsCount() = runForReal {
        firebase.given(closedEvent(spots = 2, waitingCount = 3))
        firebase.givenWaiting("Ana", "Ben", "Cara")
        val database = olga()

        DrawRepository(database).drawNames("swim")

        val event = database.savedEvent()
        assertEquals(1, event.waitingCount)
        assertEquals(2, event.takenSpots)
        assertNotNull(event.drawnAt)
        assertEquals(3, event.drawnFrom)
        assertEquals(2, event.drawnNames)
    }

    @Test
    fun everyoneGetsInWhenThereAreEnoughSpots() = runForReal {
        firebase.given(closedEvent(spots = 5, waitingCount = 2))
        firebase.givenWaiting("Ana", "Ben")
        assertEquals(setOf("ana", "ben"), DrawRepository(olga()).drawNames("swim").pickedIds())
    }

    @Test
    fun nothingHappensWhenNobodyIsWaiting() = runForReal {
        firebase.given(closedEvent())
        val database = olga()
        assertEquals(DrawOutcome.NobodyWaiting, DrawRepository(database).drawNames("swim"))
        assertEquals(null, database.savedEvent().drawnAt)
    }

    @Test
    fun aFullEventDrawsNobody() = runForReal {
        firebase.given(closedEvent(spots = 1, waitingCount = 1, takenSpots = 1))
        firebase.givenWaiting("Ana")
        firebase.given(entryOf("Ben", EntryStatus.SELECTED))
        val database = olga()
        assertEquals(DrawOutcome.NoFreeSpots, DrawRepository(database).drawNames("swim"))
        assertEquals(setOf("ana"), database.idsOf(EntryStatus.WAITING))
    }

    @Test
    fun nobodyIsPickedWhilePeopleCanStillJoin() = runForReal {
        firebase.given(openEvent(now = Instant.now()).copy(waitingCount = 1))
        firebase.givenWaiting("Ana")
        val database = olga()
        assertEquals(DrawOutcome.Failed(Problem.NotAllowed), DrawRepository(database).drawNames("swim"))
        assertEquals(setOf("ana"), database.idsOf(EntryStatus.WAITING))
    }

    @Test
    fun someoneWhoLeavesDuringTheDrawIsReplaced() = runForReal {
        firebase.given(closedEvent(spots = 2, waitingCount = 2))
        firebase.givenWaiting("Ana", "Ben")
        val ana = firebase.phoneOf("ana").database
        // The first random number is needed after the list was read, so that's when Ana leaves.
        val leavesInTheMiddle = object : Random() {
            val leaving by lazy { runBlocking { ana.leaveTheDraw("ana") } }

            override fun nextBits(bitCount: Int): Int {
                leaving
                return Default.nextBits(bitCount)
            }
        }
        assertEquals(setOf("ben"), DrawRepository(olga(), leavesInTheMiddle).drawNames("swim").pickedIds())
    }

    private suspend fun Database.leaveTheDraw(userId: String) {
        val left = savedEvent().waitingCount - 1
        firestore.batch()
            .delete(entry("swim", userId))
            .update(events.document("swim"), "waitingCount", left)
            .commit()
            .await()
    }

    @Test
    fun twoOrganizersAtOnceDrawEachSpotOnce() = runForReal {
        firebase.given(closedEvent(spots = 2, waitingCount = 5).copy(organizerIds = listOf("olga", "omar")))
        firebase.givenWaiting("Ana", "Ben", "Cara", "Dev", "Eli")
        val olga = olga()
        val omar = firebase.phoneOf("omar").database

        coroutineScope {
            listOf(olga, omar).map { async { DrawRepository(it).drawNames("swim") } }.awaitAll()
        }

        assertEquals(2, olga.idsOf(EntryStatus.SELECTED).size)
        assertEquals(2, olga.savedEvent().takenSpots)
    }
}

class PickAtRandomTest {
    private val people = listOf("ana", "ben", "cara", "dev", "eli")

    @Test
    fun nobodyIsPickedTwice() = assertEquals(people.toSet(), people.pickAtRandom(5, Random(1)).toSet())

    @Test
    fun everyoneIsPickedAboutAsOften() {
        // The same seed gives the same numbers, so this can't pass one day and fail the next.
        val random = Random(1)
        val timesPicked = List(10_000) { people.pickAtRandom(2, random) }.flatten().groupingBy { it }.eachCount()
        // Two of five people is 4,000 times out of 10,000.
        assertTrue(timesPicked.toString(), people.all { timesPicked.getValue(it) in 3_850..4_150 })
    }

    @Test
    fun joiningEarlyDoesNotMeanBeingPickedFirst() {
        val random = Random(1)
        val timesFirst = List(10_000) { people.pickAtRandom(2, random).first() }.groupingBy { it }.eachCount()
        assertTrue(timesFirst.toString(), people.all { timesFirst.getValue(it) in 1_850..2_150 })
    }
}
