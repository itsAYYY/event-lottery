package io.github.itsayyy.eventlottery.card

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlin.math.abs

enum class BackColor(internal val ground: Color) {
    /** Every card in the deck. Darker than the draw screen's royal blue, where a royal blue card would disappear. */
    Blue(CardColors.table),

    /** Only the one behind the ace. */
    Burgundy(CardColors.burgundyBack),
}

/** A card lying face down, [width] wide. Screen readers skip it, so say what it means next to it. */
@Composable
fun CardBack(width: Dp, modifier: Modifier = Modifier, color: BackColor = BackColor.Blue) {
    val unit = width / CARD_WIDTH
    Spacer(
        modifier
            .size(width, unit * CARD_HEIGHT)
            .cardShadow(unit, RoundedCornerShape(unit * CORNER_RADIUS), joined = false)
            .paint(rememberCardBackPainter(color)),
    )
}

/**
 * The back by itself, for a screen that draws many cards on one canvas. Draw it with
 * `with(painter) { draw(size) }`.
 */
@Composable
fun rememberCardBackPainter(color: BackColor = BackColor.Blue): Painter {
    val cream = Lottery.colors.cardFace
    return remember(color, cream) { CardBackPainter(color.ground, cream) }
}

/** Draws the back at any size from one set of shapes, so big and small cards match. */
private class CardBackPainter(private val ground: Color, private val cream: Color) : Painter() {
    override val intrinsicSize = Size.Unspecified

    private val area = Path().apply { addRoundRect(RoundRect(Rect(10f, 10f, 240f, 340f), CornerRadius(8f))) }
    private val lines = diamondGrid()
    private val spade = spadePath().spadeAt(left = 90f, top = 140f, size = 70f)

    override fun DrawScope.onDraw() {
        val unit = size.width / CARD_WIDTH
        drawRoundRect(cream, cornerRadius = CornerRadius(CORNER_RADIUS * unit))
        paintRing(width = rimWidth(unit), inside = false, radius = CORNER_RADIUS * unit, color = CardColors.rim)

        val scale = size.height / BACK_HEIGHT
        withTransform({
            translate((size.width - BACK_WIDTH * scale) / 2, 0f)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            clipPath(area) {
                drawRect(ground, size = Size(BACK_WIDTH, BACK_HEIGHT))
                withTransform({ scale(0.93f, 0.93f, pivot = Offset(BACK_WIDTH / 2, BACK_HEIGHT / 2)) }) {
                    drawPath(lines, cream)
                    drawPath(spade, cream)
                }
            }
        }
    }
}

private const val BACK_WIDTH = 250f
private const val BACK_HEIGHT = 350f

/**
 * Thin lines crossing into diamonds, with a bigger diamond left clear around the spade.
 *
 * The sizes are chosen so that only whole diamonds fit, and the outer points end exactly on the border.
 */
private fun diamondGrid() = Path().apply {
    val halfWidth = 30.914f
    val steepness = 1.4348f
    for (row in -3..3) {
        for (column in -3..3) {
            val isDiamond = (row + column) % 2 == 0
            val isAroundTheSpade = abs(row) + abs(column) <= 2
            if (isDiamond && !isAroundTheSpade) {
                addDiamond(
                    centre = Offset(BACK_WIDTH / 2 + column * halfWidth, BACK_HEIGHT / 2 + row * halfWidth * steepness),
                    halfWidth = halfWidth,
                    steepness = steepness,
                )
            }
        }
    }
}

private fun Path.addDiamond(centre: Offset, halfWidth: Float, steepness: Float) {
    val halfLine = 1.4f
    val outer = halfWidth + halfLine
    val inner = halfWidth - halfLine
    moveTo(centre.x, centre.y - outer * steepness)
    lineTo(centre.x + outer, centre.y)
    lineTo(centre.x, centre.y + outer * steepness)
    lineTo(centre.x - outer, centre.y)
    close()
    // Drawn the other way around, so it cuts a hole and only the line is left.
    moveTo(centre.x, centre.y - inner * steepness)
    lineTo(centre.x - inner, centre.y)
    lineTo(centre.x, centre.y + inner * steepness)
    lineTo(centre.x + inner, centre.y)
    close()
}
