package io.github.itsayyy.eventlottery.organizing

import java.util.Locale

/**
 * The colour that covers the most of a picture. Colours that look nearly the same are counted together, and the
 * answer is the average of the biggest group. For a poster with one flat background, that's exactly its colour.
 */
internal fun mainColor(pixels: IntArray): Int {
    val biggest = pixels.groupBy { it and SIMILAR }.values.maxBy { it.size }
    fun average(shift: Int) = biggest.sumOf { it ushr shift and 0xFF } / biggest.size
    return average(16) shl 16 or (average(8) shl 8) or average(0)
}

/** Written the way the database wants it, like #E8502A. */
internal fun hexColor(color: Int): String = "#" + "%06X".format(Locale.ROOT, color and 0xFFFFFF)

/** Keeps the first half of each of red, green and blue. */
private const val SIMILAR = 0xF0F0F0
