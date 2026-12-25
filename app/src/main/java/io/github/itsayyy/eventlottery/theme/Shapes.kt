package io.github.itsayyy.eventlottery.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The app's corners, as in `Lottery.shapes.button`. They're all squircles. Cards are the exception:
 * they keep plain round corners, like real ones.
 */
object LotteryShapes {
    val button = SquircleShape(24.dp)
    val bar = SquircleShape(32.dp)

    /** Something to type in or pick from. */
    val field = SquircleShape(20.dp)
    val bigField = SquircleShape(26.dp)

    /** The bar's corner minus the 6 dp gap around the tab, so the two curves run side by side. */
    val openTab = SquircleShape(26.dp)

    /** Only the top corners, because a sheet's bottom edge is the bottom of the screen. */
    val sheet = SquircleShape(topStart = 44.dp, topEnd = 44.dp, bottomEnd = 0.dp, bottomStart = 0.dp)
}

/**
 * A rectangle with squircle corners. A round corner bends all at once where the straight edge ends. A
 * squircle starts bending gradually, so it looks softer at the same size.
 *
 * It works like RoundedCornerShape: fill, clip, border and shadow all follow it.
 */
class SquircleShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {
    constructor(topStart: Dp, topEnd: Dp, bottomEnd: Dp, bottomStart: Dp) :
        this(CornerSize(topStart), CornerSize(topEnd), CornerSize(bottomEnd), CornerSize(bottomStart))

    constructor(all: Dp) : this(all, all, all, all)

    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize) =
        SquircleShape(topStart, topEnd, bottomEnd, bottomStart)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val startIsLeft = layoutDirection == LayoutDirection.Ltr
        val topLeft = if (startIsLeft) topStart else topEnd
        val topRight = if (startIsLeft) topEnd else topStart
        val bottomRight = if (startIsLeft) bottomEnd else bottomStart
        val bottomLeft = if (startIsLeft) bottomStart else bottomEnd
        val path = Path().apply {
            // Clockwise from the left end of the top edge. Each corner is measured from its own centre.
            moveTo(topLeft, 0f)
            squircleCorner(topRight).forEach { lineTo(size.width - topRight + it.y, topRight - it.x) }
            squircleCorner(bottomRight).forEach { lineTo(size.width - bottomRight + it.x, size.height - bottomRight + it.y) }
            squircleCorner(bottomLeft).forEach { lineTo(bottomLeft - it.y, size.height - bottomLeft + it.x) }
            squircleCorner(topLeft).forEach { lineTo(topLeft - it.x, topLeft - it.y) }
            close()
        }
        return Outline.Generic(path)
    }
}

/** Enough points that the straight pieces between them are less than a tenth of a pixel off the curve. */
private const val POINTS = 32

/**
 * Points along one corner, from (radius, 0) to (0, radius), where (x/radius)⁴ + (y/radius)⁴ = 1. A round
 * corner is the same with 2 in place of 4.
 */
internal fun squircleCorner(radius: Float): List<Offset> = (0..POINTS).map { point ->
    val angle = PI / 2 * point / POINTS
    // The cosine of a right angle comes out a hair below zero, which has no square root.
    val x = sqrt(cos(angle).coerceAtLeast(0.0))
    val y = sqrt(sin(angle))
    Offset((radius * x).toFloat(), (radius * y).toFloat())
}
