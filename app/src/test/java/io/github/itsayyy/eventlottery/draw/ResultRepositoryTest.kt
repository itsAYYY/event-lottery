package io.github.itsayyy.eventlottery.draw

import com.google.firebase.Timestamp
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.runForReal
import java.time.Instant
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Ana and Ben are in a draw for one spot, each on their own phone. */
@RunWith(RobolectricTestRunner::class)
class ResultRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private suspend fun olgasDraw() = DrawRepository(firebase.phoneOf("olga").database)

    private suspend fun DrawRepository.drawOne() = (drawNames("swim") as DrawOutcome.Drawn).picked.single().userId

    /** What the server has, once everything this phone sent has arrived or was refused. */
    private suspend fun Database.entryOnTheServer(userId: String): Entry {
        firestore.waitForPendingWrites().await()
        return entry("swim", userId).get(Source.SERVER).await().toObject<Entry>()!!
    }

    private suspend fun Database.faceDown(userId: String): Timestamp? {
        val entry = entryOnTheServer(userId)
        val event = events.document("swim").get(Source.SERVER).await().toObject<Event>()!!
        return event.faceDownResult(entry, Instant.now())
    }

    private suspend fun Database.turnOver(userId: String) =
        ResultRepository(this).turnedOver(entryOnTheServer(userId), faceDown(userId)!!)

    @Test
    fun bothCanTurnTheirCardAndAReplacementDrawTurnsItFaceDownAgain() = runForReal {
        firebase.given(closedEvent(spots = 1, waitingCount = 2))
        firebase.givenWaiting("Ana", "Ben")
        val phones = listOf("ana", "ben").associateWith { firebase.phoneOf(it) }

        val draw = olgasDraw()
        val picked = draw.drawOne()
        val other = (phones.keys - picked).single()
        val pickedPhone = phones.getValue(picked)
        val otherPhone = phones.getValue(other)
        assertNotNull(pickedPhone.database.faceDown(picked))
        assertNotNull(otherPhone.database.faceDown(other))

        pickedPhone.database.turnOver(picked)
        otherPhone.database.turnOver(other)
        assertNull(pickedPhone.database.faceDown(picked))
        assertNull(otherPhone.database.faceDown(other))

        AnswerRepository(pickedPhone.database, pickedPhone.account).decline("swim")
        assertEquals(other, draw.drawOne())
        assertNotNull(otherPhone.database.faceDown(other))
    }

    @Test
    fun someoneWhoIsNotPickedAgainGetsAFaceDownCardToo() = runForReal {
        val firstDraw = daysAgo(1)
        firebase.given(closedEvent(spots = 1, waitingCount = 2).copy(drawnAt = firstDraw))
        listOf("Ana", "Ben").forEach { firebase.given(entryOf(it).copy(seenDrawAt = firstDraw)) }

        val picked = olgasDraw().drawOne()

        val other = (setOf("ana", "ben") - picked).single()
        val database = firebase.phoneOf(other).database
        assertEquals(EntryStatus.WAITING, database.savedEntry(other).status)
        assertNotNull(database.faceDown(other))
    }

    @Test
    fun aDrawWhileTheCardIsTurningLeavesTheNewResultFaceDown() = runForReal {
        val firstDraw = daysAgo(1)
        firebase.given(closedEvent(spots = 1, waitingCount = 1).copy(drawnAt = firstDraw))
        firebase.givenWaiting("Ana")
        val ana = firebase.phoneOf("ana").database
        val whatSheSaw = ana.savedEntry("ana")

        olgasDraw().drawOne()
        ResultRepository(ana).turnedOver(whatSheSaw, firstDraw)

        assertNull(ana.entryOnTheServer("ana").seenDrawAt)
        assertNotNull(ana.faceDown("ana"))
    }

    @Test
    fun theEventPageKnowsRightAwayAndTheServerOnceThereIsAConnection() = runForReal {
        coroutineScope {
            val draw = daysAgo(1)
            firebase.given(closedEvent(waitingCount = 1).copy(drawnAt = draw))
            firebase.givenWaiting("Ana")
            val ana = firebase.phoneOf("ana")
            val page = MutableStateFlow<Live<Entry?>>(Live.Loading)
            val openPage = launch { EntryRepository(ana.database, ana.account).myEntry("swim").collect { page.value = it } }
            val before = (page.first { it is Live.Here } as Live.Here).value!!
            ana.database.firestore.disableNetwork().await()

            ResultRepository(ana.database).turnedOver(before, draw)
            page.first { it is Live.Here && it.value?.seenDrawAt == draw }

            ana.database.firestore.enableNetwork().await()
            assertEquals(draw, ana.database.entryOnTheServer("ana").seenDrawAt)
            openPage.cancel()
        }
    }
}
