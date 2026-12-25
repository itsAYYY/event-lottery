package io.github.itsayyy.eventlottery.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleLinesTest {
    // Every letter counts as half as wide as it is tall, close enough to the real title font.
    private fun fit(name: String) =
        fitTitle(name, maxWidth = 181f, largest = 54f, smallest = 18f) { it.length * 0.45f }

    @Test
    fun shortNameIsStackedAtFullSize() {
        assertEquals(TitleLines(listOf("Open", "mic"), 54f), fit("Open mic"))
    }

    @Test
    fun evenLinesWinWhenTheSizeIsTheSame() {
        assertEquals(listOf("Learn", "to swim"), fit("Learn to swim").lines)
    }

    @Test
    fun longNameGetsMoreLinesToKeepItsLettersBig() {
        assertEquals(
            listOf("Beginner", "watercolour", "workshop"),
            fit("Beginner watercolour workshop").lines,
        )
    }

    @Test
    fun longWordShrinksUntilItFits() {
        val title = fit("Photography")
        assertEquals(listOf("Photography"), title.lines)
        assertEquals(181f, title.size * 11 * 0.45f, 0.1f)
    }

    @Test
    fun veryLongNameStopsAtFourLinesAndTheSmallestSize() {
        val title = fit("The very long annual general meeting of the neighbourhood community garden and tool library")
        assertTrue(title.lines.size <= 4)
        assertEquals(18f, title.size, 0f)
    }

    @Test
    fun extraSpacesAreIgnored() {
        assertEquals(listOf("Book", "swap"), fit("  Book   swap ").lines)
    }

    @Test
    fun emptyNameStillGivesOneLine() {
        assertEquals(listOf(""), fit("").lines)
    }
}
