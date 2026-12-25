package io.github.itsayyy.eventlottery.card

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlin.math.max

// What the front and the back of a card have in common.

/** A tight shadow and a wide one, so the card looks like it lies on something. A joined card's is a little darker. */
internal fun Modifier.cardShadow(unit: Dp, shape: Shape, joined: Boolean) = this
    .dropShadow(shape, shadow(unit, down = 0.35f, blur = 0.5f, strength = if (joined) 0.16f else 0.14f))
    .dropShadow(shape, shadow(unit, down = 1.2f, blur = 2.2f, strength = if (joined) 0.24f else 0.2f))

private fun shadow(unit: Dp, down: Float, blur: Float, strength: Float) = Shadow(
    radius = unit * blur,
    color = Color(0xFF190C05).copy(alpha = strength),
    offset = DpOffset(x = 0.dp, y = unit * down),
)

/** The faint line around a cream card, which keeps it from melting into the page. */
internal fun DrawScope.rimWidth(unit: Float) = max(0.6f * density, 0.06f * unit)

/** A thin line that follows the edge of a card with corners of this [radius], just [inside] or just outside it. */
internal fun DrawScope.paintRing(width: Float, inside: Boolean, radius: Float, color: Color) {
    val shift = if (inside) width / 2 else -width / 2
    drawRoundRect(
        color = color,
        topLeft = Offset(shift, shift),
        size = Size(size.width - 2 * shift, size.height - 2 * shift),
        cornerRadius = CornerRadius(radius - shift),
        style = Stroke(width),
    )
}
