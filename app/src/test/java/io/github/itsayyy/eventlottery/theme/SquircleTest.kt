package io.github.itsayyy.eventlottery.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SquircleTest {
    private val onePixelPerDp = Density(1f)

    @Test
    fun everyPointIsOnTheCurve() {
        val furthestOff = squircleCorner(24f).maxOf { abs((it.x / 24).pow(4) + (it.y / 24).pow(4) - 1) }
        assertEquals(0f, furthestOff, 0.001f)
    }

    @Test
    fun aCornerStartsAndEndsOnTheStraightEdges() {
        assertEquals(Offset(24f, 0f), squircleCorner(24f).first())
        assertEquals(24f, squircleCorner(24f).last().y, 0.001f)
        assertEquals(0f, squircleCorner(24f).last().x, 0.001f)
    }

    @Test
    fun itReachesFurtherIntoTheCornerThanARoundOne() {
        val middle = squircleCorner(24f)[16]
        assertTrue(hypot(middle.x, middle.y) > 24f * 1.18f)
    }

    @Test
    fun theShapeFillsItsWholeSize() {
        assertEquals(Rect(0f, 0f, 200f, 64f), outline(SquircleShape(32.dp), Size(200f, 64f)).bounds)
    }

    @Test
    fun cornersThatAreTooBigShrinkToFit() {
        assertEquals(Rect(0f, 0f, 200f, 40f), outline(SquircleShape(32.dp), Size(200f, 40f)).bounds)
    }

    @Test
    fun aSheetHasSquareCornersAtTheBottom() {
        val path = (outline(LotteryShapes.sheet, Size(400f, 300f)) as Outline.Generic).path
        val corners = PathMeasure().apply { setPath(path, true) }
        // Measured along the edge, a square corner is longer than a squircle of the same size.
        val allSquircles = (outline(SquircleShape(44.dp), Size(400f, 300f)) as Outline.Generic).path
        val shorter = PathMeasure().apply { setPath(allSquircles, true) }
        assertTrue(corners.length > shorter.length + 10f)
    }

    private fun outline(shape: SquircleShape, size: Size) =
        shape.createOutline(size, LayoutDirection.Ltr, onePixelPerDp)
}
