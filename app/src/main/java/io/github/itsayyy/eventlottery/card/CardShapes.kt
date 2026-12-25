package io.github.itsayyy.eventlottery.card

import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser

/** The spade, drawn in a square of 100 by 100. */
private const val SPADE =
    "M50 0C55.5 17 95 36.5 95 63C95 77.5 84.5 86 73 86C64.5 86 57.5 81.5 53.5 74.5" +
        "C54.5 85.5 59 93.5 67.5 100H32.5C41 93.5 45.5 85.5 46.5 74.5" +
        "C42.5 81.5 35.5 86 27 86C15.5 86 5 77.5 5 63C5 36.5 44.5 17 50 0z"

/**
 * The words IN DRAW, 100 tall, in Archivo at its widest and heaviest. They are a shape instead of
 * text so they look the same on every card, however small.
 */
private const val IN_DRAW =
    "M0 100V-0.3H36V100ZM49 100V-0.3H80.3L129.9 41.5Q130.8 42.3 132.4 43.7Q134 45.2 135.7 46.8" +
        "Q137.5 48.4 138.9 49.7H140.4Q140.4 47.7 140.4 44.2Q140.4 40.8 140.4 37.6V-0.3H174.2V100" +
        "H143.2L96.1 60.5Q93 58 89.6 55Q86.2 51.9 84.1 50H82.8Q82.8 52 82.8 55.8Q82.8 59.5 82.8 63.3" +
        "V100ZM234.2 100V-0.3H292.5Q311.2 -0.3 324.7 5.5Q338.3 11.4 345.6 22.6Q352.9 33.8 352.9 49.9" +
        "Q352.9 65.9 345.6 77.1Q338.3 88.3 324.7 94.2Q311.2 100 292.5 100ZM270.2 75.1H290.3" +
        "Q296.3 75.1 301 73.3Q305.7 71.6 309 68.4Q312.4 65.3 314.1 61Q315.9 56.7 315.9 51.5V48" +
        "Q315.9 42.7 314.1 38.5Q312.4 34.3 309 31.1Q305.7 28 301 26.3Q296.3 24.6 290.3 24.6H270.2Z" +
        "M365.9 100V-0.3H452.8Q464 -0.3 471.5 4.4Q479 9 482.8 16.6Q486.6 24.2 486.6 32.9" +
        "Q486.6 43 482.1 50.8Q477.7 58.6 469.1 63.3L488.9 100H448.2L433.1 68.7H401.9V100Z" +
        "M401.9 43.7H440.1Q444.2 43.7 446.9 41.2Q449.7 38.6 449.7 34.1Q449.7 31 448.4 28.9" +
        "Q447.1 26.8 445 25.7Q442.9 24.6 440.1 24.6H401.9ZM501.9 100L550.5 -0.3H590.1L638.7 100H600" +
        "L594 86.7H544.9L539.1 100ZM555.9 61.8H583.1L576.1 44.9Q575.7 43.7 574.9 41.8" +
        "Q574.2 39.8 573.3 37.3Q572.5 34.8 571.7 32.4Q570.9 29.9 570.1 27.8H569.1Q568.2 30.3 567.1 33.5" +
        "Q565.9 36.7 564.8 39.8Q563.7 42.9 562.8 44.9ZM681.1 100L651.7 -0.3H688.4L700.3 44.2" +
        "Q701.4 47.7 702.1 51Q702.8 54.4 703.4 57.1Q704 59.8 704.3 61.4H705.3Q705.6 59.8 706 57.6" +
        "Q706.5 55.4 706.9 53.1Q707.3 50.7 707.9 48.4Q708.5 46.1 708.9 44.2L720.3 -0.3H764.2L775.4 44.2" +
        "Q776.1 46.8 776.8 49.9Q777.5 53.1 778 56.1Q778.6 59.2 779.1 61.4H780.1Q780.4 59.6 780.9 57.4" +
        "Q781.4 55.2 781.9 52.9Q782.4 50.6 783 48.3Q783.6 46.1 784 44.2L796.1 -0.3H829.5L800 100H758.6" +
        "L744.2 43.6Q743.6 41.1 743 38.6Q742.3 36.2 741.9 34.1Q741.4 32.1 741.2 30.9H740.1" +
        "Q739.7 32.7 739.1 35Q738.5 37.3 738 39.6Q737.5 41.8 737.1 43.6L722.5 100Z"

internal fun spadePath(): Path = PathParser().parsePathString(SPADE).toPath()

/** One spade with its top left corner at ([left], [top]). */
internal fun Path.spadeAt(left: Float, top: Float, size: Float): Path = moved {
    translate(left, top)
    scale(size / 100, size / 100)
}

/** One spade around ([centreX], [centreY]), leaning by [degrees]. */
internal fun Path.leaningSpade(centreX: Float, centreY: Float, size: Float, degrees: Float): Path = moved {
    translate(centreX, centreY)
    rotateZ(degrees)
    scale(size / 100, size / 100)
    translate(-50f, -50f)
}

/**
 * Spade, IN DRAW, spade, IN DRAW, spade, along the top and bottom edges of a joined card with its
 * corners off. [unit] is the size of one card unit in pixels.
 */
internal fun inDrawEdges(spade: Path, unit: Float): Path {
    val words = PathParser().parsePathString(IN_DRAW).toPath()
    val scale = 0.0061f * unit
    val edges = Path()
    for (top in floatArrayOf(0.235f, 34.555f)) {
        for (left in floatArrayOf(6.535f, 13.805f)) {
            edges.addPath(words.moved { translate(left * unit, top * unit); scale(scale, scale) })
        }
        for (left in floatArrayOf(5.125f, 12.395f, 19.665f)) {
            edges.addPath(spade.moved { translate(left * unit, top * unit); scale(scale, scale) })
        }
    }
    return edges
}

/** The little spades hidden in the foil. They only show where the light is. */
internal fun foilSpades(spade: Path, unit: Float): Path {
    val spacing = 3.125f
    val size = 1.9375f
    val pattern = Path()
    for (row in 0 until 12) {
        for (column in 0 until 9) {
            // Every other row is shifted, so the spades sit like tiles on a floor.
            if ((row + column) % 2 == 0) {
                val centreX = (column * spacing + 1.405f) * unit
                val centreY = (row * spacing + 1.692f) * unit
                pattern.addPath(spade.leaningSpade(centreX, centreY, size * unit, degrees = -14f))
            }
        }
    }
    return pattern
}

private fun Path.moved(transform: Matrix.() -> Unit): Path {
    val copy = Path()
    copy.addPath(this)
    copy.transform(Matrix().apply(transform))
    return copy
}
