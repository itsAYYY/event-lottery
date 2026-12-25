package io.github.itsayyy.eventlottery.draw

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.runForReal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Two people and one spot, from the first draw to the second, on three phones. */
@RunWith(RobolectricTestRunner::class)
class AnotherChanceTest {
    @get:Rule
    val firebase = PretendFirebase()

    private fun DrawOutcome.pickedId() = (this as DrawOutcome.Drawn).picked.single().userId

    private fun PretendFirebase.Phone.answers() = AnswerRepository(database, account)

    @Test
    fun someoneWhoWasNotPickedGetsTheSpotThatWasDeclined() = runForReal {
        firebase.given(closedEvent(spots = 1, waitingCount = 2))
        firebase.givenWaiting("Ana", "Ben")
        val draw = DrawRepository(firebase.phoneOf("olga").database)
        val phones = listOf("ana", "ben").associateWith { firebase.phoneOf(it) }

        val first = draw.drawNames("swim").pickedId()
        val other = (phones.keys - first).single()
        assertEquals(EntryStatus.WAITING, phones.getValue(other).database.savedEntry(other).status)

        phones.getValue(first).answers().decline("swim")
        assertEquals(other, draw.drawNames("swim").pickedId())
        assertEquals(AnswerResult.Saved, phones.getValue(other).answers().accept("swim"))
    }

    @Test
    fun someoneWhoDeclinedIsNotPickedAgain() = runForReal {
        firebase.given(closedEvent(spots = 1, waitingCount = 1))
        firebase.givenWaiting("Ana")
        val draw = DrawRepository(firebase.phoneOf("olga").database)
        draw.drawNames("swim")
        firebase.phoneOf("ana").answers().decline("swim")
        assertEquals(DrawOutcome.NobodyWaiting, draw.drawNames("swim"))
    }

    @Test
    fun someoneWhoLeavesAfterNotBeingPickedIsOutOfTheNextDraw() = runForReal {
        firebase.given(closedEvent(spots = 1, waitingCount = 2, takenSpots = 1).copy(drawnAt = daysAgo(1)))
        firebase.given(entryOf("Ana", EntryStatus.SELECTED).copy(selectedAt = daysAgo(1)))
        firebase.givenWaiting("Ben", "Cara")
        val ben = firebase.phoneOf("ben")
        EntryRepository(ben.database, ben.account).leave("swim")
        firebase.phoneOf("ana").answers().decline("swim")

        val draw = DrawRepository(firebase.phoneOf("olga").database)
        assertEquals("cara", draw.drawNames("swim").pickedId())
    }
}
