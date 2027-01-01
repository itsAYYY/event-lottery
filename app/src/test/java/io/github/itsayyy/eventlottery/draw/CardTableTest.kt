package io.github.itsayyy.eventlottery.draw

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardTableTest {
    private fun people(count: Int) = List(count) { "person$it" }

    /** With the animations off, so every card is where it belongs right away. */
    private fun tableFor(waiting: Int, spots: Int) = CardTable(people(waiting), spots, isForEveryone = waiting <= spots, moves = false)

    /** Whether all of them are between the sides, and between the words and the edge of the table. */
    private fun Places.allFit(count: Int, top: Float = 0f) = (0 until count).all { index ->
        val at = of(index)
        val width = SMALL_CARD_WIDTH * size / 2
        val height = SMALL_CARD_HEIGHT * size / 2
        at.x - width >= 20 && at.x + width <= TABLE_WIDTH - 20 && at.y - height >= 136 + top && at.y + height <= TABLE_HEIGHT
    }

    @Test
    fun drawnCardsFitOnTheTableHoweverManyThereAre() {
        val counts = listOf(1, 3, 12, 20, 60, 100, 240)
        assertEquals(counts, counts.filter { placesFor(it).allFit(it) })
        assertTrue("under the words for everyone", placesFor(12, top = 74f).allFit(12, top = 74f))
    }

    @Test
    fun aFewCardsAreBiggerAndALotOfThemShowASpade() {
        assertTrue(placesFor(3).size > placesFor(20).size)
        assertFalse(placesFor(20).isTiny)
        assertTrue(placesFor(200).isTiny)
    }

    @Test
    fun everyoneHasACardUntilTheTableIsFull() {
        assertEquals(144, tableFor(waiting = 144, spots = 20).cards.size)
        assertEquals(144, tableFor(waiting = 500, spots = 60).cards.size)
    }

    @Test
    fun aBiggerWaitingListGetsMoreRows() {
        assertEquals(0, tableFor(waiting = 48, spots = 20).cards.maxOf { it.row })
        assertEquals(1, tableFor(waiting = 49, spots = 20).cards.maxOf { it.row })
        assertEquals(2, tableFor(waiting = 144, spots = 20).cards.maxOf { it.row })
    }

    @Test
    fun theDrawnCardsAreTheOnesThatWerePicked() {
        val table = tableFor(waiting = 48, spots = 2)
        table.showTheEnd(listOf("person40", "person7"))
        assertEquals(listOf("person40", "person7"), table.cards.filter { it.isDrawn }.map { it.who })
        assertEquals(2, table.drawn)
    }

    @Test
    fun someoneWithoutACardOnTheTableStillGetsOneWhenTheyArePicked() {
        val table = tableFor(waiting = 500, spots = 1)
        table.showTheEnd(listOf("person499"))
        assertEquals("person499", table.cards.single { it.isDrawn }.who)
    }

    @Test
    fun aVeryBigDrawCountsEveryNameButShowsAsManyCardsAsFit() {
        val table = tableFor(waiting = 2_000, spots = 1_000)
        table.showTheEnd(people(1_000))
        assertEquals(1_000, table.drawn)
        assertEquals(240, table.cards.count { it.isDrawn })
    }

    @Test
    fun onlyTheRowUnderTheFingerLifts() {
        val table = tableFor(waiting = 144, spots = 20)
        table.touch(Offset(206f, 320f + 62 + 40))
        repeat(20) { table.step(16f) }
        val lifted = table.cards.filter { it.lift > 5 }.map { it.row }.distinct()
        assertEquals(1, lifted.size)
        table.touch(null)
        repeat(40) { table.step(16f) }
        assertTrue(table.cards.none { it.lift > 1 })
    }
}
