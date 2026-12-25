package io.github.itsayyy.eventlottery.card

import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser

/** The spade, drawn in a square of 100 by 100. */
private const val SPADE =
    "M50 0C55.5 17 95 36.5 95 63C95 77.5 84.5 86 73 86C64.5 86 57.5 81.5 53.5 74.5" +
        "C54.5 85.5 59 93.5 67.5 100H32.5C41 93.5 45.5 85.5 46.5 74.5" +
        "C42.5 81.5 35.5 86 27 86C15.5 86 5 77.5 5 63C5 36.5 44.5 17 50 0z"

// The words on the foil edge, 100 tall, in Archivo at its widest and heaviest. They are shapes instead of
// text so they look the same on every card, however small.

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

private const val PICKED =
    "M0 100V0H80.4Q90.3 0 97.8 4.4Q105.4 8.9 109.6 16.8Q113.8 24.7 113.8 35Q113.8 45.6 109.5 53.6" +
        "Q105.2 61.6 97.7 66Q90.1 70.3 80.4 70.3H35.9V100ZM35.9 45.5H70.3Q75.9 45.5 78.6 42.9" +
        "Q81.2 40.2 81.2 35.2Q81.2 31.7 80 29.4Q78.8 27.2 76.4 26Q74 24.9 70.3 24.9H35.9ZM125.7 100V0H161.6" +
        "V100ZM243.2 101.7Q221.5 101.7 207.3 95.9Q193 90 186 78.5Q178.9 67 178.9 50Q178.9 25.1 195.3 11.7" +
        "Q211.8 -1.7 243.5 -1.7Q260.9 -1.7 274.1 3.7Q287.4 9.2 294.8 18.8Q302.3 28.5 302.3 41.1H267.4" +
        "Q267.4 35.9 264.4 31.8Q261.3 27.8 255.8 25.4Q250.3 23.1 242.9 23.1Q233.6 23.1 227.5 26.5" +
        "Q221.5 29.8 218.7 35.5Q215.8 41.1 215.8 48.1V51.7Q215.8 58.4 218.7 64.2Q221.5 69.9 227.3 73.4" +
        "Q233.1 76.9 242.2 76.9Q250.4 76.9 256.3 74.7Q262.2 72.5 265.3 68.6Q268.5 64.7 268.5 59.4H302.3" +
        "Q302.3 71.7 295.3 81.2Q288.2 90.8 275 96.3Q261.8 101.7 243.2 101.7ZM319.6 100V0H355.5V44.2L403.9 0" +
        "H448.4L404.2 40.8L449.6 100H405.8L377.8 62.4L355.5 80.4V100ZM463.2 100V0H570.1V24.9H499.3V37.8" +
        "H560.3V61.3H499.3V75.1H571.2V100ZM588.2 100V0H646.4Q665 0 678.5 5.8Q692 11.6 699.3 22.8" +
        "Q706.5 34 706.5 50Q706.5 66 699.3 77.2Q692 88.4 678.5 94.2Q665 100 646.4 100ZM624.1 75.1H644.2" +
        "Q650.1 75.1 654.8 73.4Q659.4 71.7 662.8 68.5Q666.1 65.4 667.9 61.1Q669.6 56.8 669.6 51.6V48.1" +
        "Q669.6 42.9 667.9 38.7Q666.1 34.4 662.8 31.3Q659.4 28.2 654.8 26.5Q650.1 24.9 644.2 24.9H624.1Z"

private const val GOING =
    "M60.9 101.7Q30.5 101.7 15.3 89Q0 76.2 0 50Q0 32.8 8.1 21.4Q16.1 9.9 31.4 4.1Q46.7 -1.7 68.2 -1.7" +
        "Q81 -1.7 92.2 0.7Q103.5 3.1 112.1 7.8Q120.8 12.5 125.7 19.6Q130.5 26.7 130.5 36.2H95.6" +
        "Q95.6 33.1 93.6 30.7Q91.6 28.2 87.9 26.5Q84.3 24.9 79.7 24Q75 23.1 69.8 23.1Q61.5 23.1 55.3 24.8" +
        "Q49.1 26.5 45 29.7Q40.8 33 38.8 37.6Q36.8 42.3 36.8 48.3V51.7Q36.8 60.3 40.2 65.9" +
        "Q43.6 71.5 50.4 74.2Q57.3 76.9 67.6 76.9Q75 76.9 81.4 75.6Q87.8 74.3 91.6 71.6Q95.5 68.9 95.5 65.1" +
        "V64.5H65.1V44.2H130.7V100H110.3L107.1 89Q101.3 93.2 94.3 96.1Q87.4 99 79.1 100.4" +
        "Q70.8 101.7 60.9 101.7ZM213.7 101.7Q193.4 101.7 178.4 95.5Q163.4 89.2 155.2 77.7" +
        "Q147.1 66.1 147.1 50.1Q147.1 33.9 155.2 22.2Q163.4 10.6 178.4 4.4Q193.4 -1.7 213.7 -1.7" +
        "Q234.4 -1.7 249.3 4.4Q264.2 10.6 272.4 22.2Q280.5 33.9 280.5 50.1Q280.5 66.1 272.4 77.7" +
        "Q264.2 89.2 249.3 95.5Q234.4 101.7 213.7 101.7ZM213.8 76.9Q220.6 76.9 226.2 75.1" +
        "Q231.7 73.3 235.6 69.8Q239.5 66.4 241.6 61.8Q243.6 57.1 243.6 51.6V48.1Q243.6 42.6 241.6 38" +
        "Q239.5 33.4 235.6 30.1Q231.7 26.7 226.2 24.9Q220.6 23.1 213.8 23.1Q207 23.1 201.5 24.9" +
        "Q195.9 26.7 192 30.1Q188.1 33.4 186 38Q184 42.6 184 48.1V51.6Q184 57.1 186 61.8" +
        "Q188.1 66.4 192 69.8Q195.9 73.3 201.5 75.1Q207 76.9 213.8 76.9ZM297.8 100V0H333.7V100ZM355.2 100V0" +
        "H386.5L435.9 41.7Q436.8 42.4 438.4 43.9Q440 45.3 441.7 46.9Q443.5 48.5 444.9 49.9H446.4" +
        "Q446.4 47.8 446.4 44.4Q446.4 41 446.4 37.8V0H480.1V100H449.1L402.2 60.6Q399.1 58.1 395.7 55.1" +
        "Q392.3 52 390.3 50.1H389Q389 52.2 389 55.9Q389 59.6 389 63.4V100ZM558.3 101.7Q527.9 101.7 512.6 89" +
        "Q497.4 76.2 497.4 50Q497.4 32.8 505.5 21.4Q513.5 9.9 528.8 4.1Q544 -1.7 565.6 -1.7" +
        "Q578.3 -1.7 589.6 0.7Q600.9 3.1 609.5 7.8Q618.2 12.5 623 19.6Q627.9 26.7 627.9 36.2H593" +
        "Q593 33.1 591 30.7Q589 28.2 585.3 26.5Q581.7 24.9 577 24Q572.4 23.1 567.2 23.1" +
        "Q558.9 23.1 552.7 24.8Q546.5 26.5 542.4 29.7Q538.2 33 536.2 37.6Q534.2 42.3 534.2 48.3V51.7" +
        "Q534.2 60.3 537.6 65.9Q541 71.5 547.8 74.2Q554.7 76.9 565 76.9Q572.4 76.9 578.8 75.6" +
        "Q585.2 74.3 589 71.6Q592.9 68.9 592.9 65.1V64.5H562.5V44.2H628.1V100H607.7L604.5 89" +
        "Q598.7 93.2 591.7 96.1Q584.7 99 576.5 100.4Q568.2 101.7 558.3 101.7Z"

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
 * Spade, word, spade, word, spade, along the top and bottom edges of a foil card with its corners off.
 * Everything is in card units, and [unit] is the size of one in pixels.
 */
internal fun foilEdges(word: FoilWord, spade: Path, unit: Float, cardWidth: Float, cardHeight: Float): Path {
    val (path, firstLeft) = when (word) {
        FoilWord.InDraw -> IN_DRAW to 6.535f
        FoilWord.Picked -> PICKED to 6.91f
        FoilWord.Going -> GOING to 7.149f
    }
    val shape = PathParser().parsePathString(path).toPath()
    val scale = 0.0061f * unit
    // The numbers are for a normal card. On a wider one, all of it stays in the middle.
    val shift = (cardWidth - CARD_WIDTH) / 2
    val edges = Path()
    for (top in floatArrayOf(0.235f, cardHeight - 0.845f)) {
        for (left in floatArrayOf(firstLeft, firstLeft + 7.27f)) {
            edges.addPath(shape.moved { translate((left + shift) * unit, top * unit); scale(scale, scale) })
        }
        for (left in floatArrayOf(5.125f, 12.395f, 19.665f)) {
            edges.addPath(spade.moved { translate((left + shift) * unit, top * unit); scale(scale, scale) })
        }
    }
    return edges
}

/** The little spades hidden in the foil. They only show where the light is. */
internal fun foilSpades(spade: Path, unit: Float, cardWidth: Float, cardHeight: Float): Path {
    val spacing = 3.125f
    val size = 1.9375f
    val pattern = Path()
    for (row in 0..(cardHeight / spacing).toInt()) {
        for (column in 0..(cardWidth / spacing).toInt()) {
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
