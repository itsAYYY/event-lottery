package io.github.itsayyy.eventlottery.card

import kotlin.math.max
import kotlin.math.min

/** An event's name, split into lines, and the text size that fits them. */
data class TitleLines(val lines: List<String>, val size: Float)

/**
 * Splits [name] so its letters come out as big as they can, up to [largest].
 *
 * Names with more than one word always get at least two lines, because a stacked name fills the
 * card better. When several splits allow the same size, the one with the fewest and most even
 * lines wins. [widthAtSizeOne] measures a line of text at size 1.
 */
fun fitTitle(
    name: String,
    maxWidth: Float,
    largest: Float,
    smallest: Float,
    widthAtSizeOne: (String) -> Float,
): TitleLines {
    val words = name.trim().split(Regex("\\s+"))
    val fewestLines = min(2, words.size)
    val mostLines = min(MOST_LINES, words.size)
    val best = (fewestLines..mostLines)
        .flatMap { count -> splits(words, count) }
        .map { lines ->
            val widest = lines.maxOf(widthAtSizeOne)
            Candidate(lines, widest, size = min(largest, maxWidth / max(widest, 0.01f)))
        }
        .sortedWith(compareByDescending<Candidate> { it.size }.thenBy { it.lines.size }.thenBy { it.widest })
        .first()
    return TitleLines(best.lines, max(best.size, smallest))
}

private const val MOST_LINES = 4

private class Candidate(val lines: List<String>, val widest: Float, val size: Float)

/** Every way to put [words] on exactly [count] lines without changing their order. */
private fun splits(words: List<String>, count: Int): List<List<String>> {
    if (count == 1) return listOf(listOf(words.joinToString(" ")))
    return (1..words.size - count + 1).flatMap { first ->
        val line = words.take(first).joinToString(" ")
        splits(words.drop(first), count - 1).map { rest -> listOf(line) + rest }
    }
}
