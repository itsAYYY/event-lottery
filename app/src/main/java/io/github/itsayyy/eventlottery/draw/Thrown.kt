package io.github.itsayyy.eventlottery.draw

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseIn
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The spades and little cards that fly around the big moments. They're measured from the middle of the card. */
internal class Thrown(private val random: Random) {
    private val pieces = mutableListOf<Piece>()

    val isEmpty: Boolean get() = pieces.isEmpty()

    private class Piece(
        val milliseconds: Float,
        /** Negative while it still has to wait. */
        var age: Float,
        val draw: DrawScope.(share: Float, spade: Path) -> Unit,
    )

    fun step(milliseconds: Float) {
        pieces.forEach { it.age += milliseconds }
        pieces.removeAll { it.age >= it.milliseconds }
    }

    fun clear() = pieces.clear()

    fun DrawScope.draw(spade: Path) = pieces.forEach { if (it.age >= 0) it.draw(this, it.age / it.milliseconds, spade) }

    /** Spades fly out from the card, or get pulled in towards it. */
    fun throwSpades(count: Int, milliseconds: Float, isInward: Boolean = false) = repeat(count) { index ->
        val direction = random.nextFloat() * 2 * PI.toFloat()
        val far = 330 + random.nextFloat() * 220
        val size = 14 + random.nextFloat() * if (isInward) 10 else 24
        val turn = (random.nextFloat() - 0.5f) * 500
        val ink = listOf(Cream, Color(0xFFFFB9CA), Color(0xFFA9B7F3))[index % 3]
        pieces += Piece(milliseconds * (0.75f + random.nextFloat() * 0.5f), age = 0f) { share, spade ->
            val moved = if (isInward) 1 - EaseIn.transform(share) else FlyingOut.transform(share)
            val alpha = when {
                isInward -> if (share < 0.4f) 0.9f * share / 0.4f else 0.9f * (1 - share) / 0.6f
                else -> if (share < 0.6f) 1f else (1 - share) / 0.4f
            }
            drawSpade(
                spade, ink, alpha,
                x = cos(direction) * (60 + (far - 60) * moved),
                y = sin(direction) * (90 + (far * 1.3f - 90) * moved),
                size = size * (0.4f + 0.6f * moved),
                degrees = turn * moved,
            )
        }
    }

    /** Spades and little cards that rain down over a screen that's [width] wide. [top] is above it, and they fall [down]. */
    fun rain(width: Float, top: Float, down: Float) = repeat(36) { index ->
        val x = (random.nextFloat() - 0.5f) * width
        val drift = (random.nextFloat() - 0.5f) * 160
        val size = 16 + random.nextFloat() * 14
        val from = (random.nextFloat() - 0.5f) * 360
        val to = (random.nextFloat() - 0.5f) * 900
        val ink = listOf(Color(0xFF2743C4), Color(0xFF5F78E6), Color(0xFFA8465F), Color(0xFFF3EADB), Color(0xFFA9B7F3))[index % 5]
        pieces += Piece(1_300 + random.nextFloat() * 1_100, age = -random.nextFloat() * 350) { share, spade ->
            val fallen = Falling.transform(share)
            val at = Offset(x + drift * fallen, top + down * fallen)
            val degrees = from + (to - from) * fallen
            if (index % 2 == 0) drawSpade(spade, ink, 1f, at.x, at.y, size * 1.2f, degrees) else drawLittleCard(ink, at, size, degrees)
        }
    }

    private fun DrawScope.drawLittleCard(ink: Color, at: Offset, width: Float, degrees: Float) = withTransform({
        translate(at.x, at.y)
        rotate(degrees, Offset.Zero)
    }) {
        val corner = Offset(-width / 2, -width * 0.65f)
        val size = Size(width, width * 1.3f)
        drawRoundRect(ink, corner, size, CornerRadius(3f))
        drawRoundRect(Cream, corner, size, CornerRadius(3f), Stroke(2.5f))
    }
}

/** [spade] is drawn in a square of 100 by 100, like `spadePath` makes it. */
internal fun DrawScope.drawSpade(spade: Path, ink: Color, alpha: Float, x: Float, y: Float, size: Float, degrees: Float) = withTransform({
    translate(x, y)
    rotate(degrees, Offset.Zero)
    scale(size / 100, size / 100, Offset.Zero)
    translate(-50f, -50f)
}) {
    drawPath(spade, ink, alpha = alpha.coerceIn(0f, 1f))
}

private val Cream = Color(0xFFFFFBF4)
private val FlyingOut = CubicBezierEasing(0.1f, 0.7f, 0.3f, 1f)
private val Falling = CubicBezierEasing(0.3f, 0.2f, 0.7f, 0.9f)
