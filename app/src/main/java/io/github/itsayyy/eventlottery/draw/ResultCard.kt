package io.github.itsayyy.eventlottery.draw

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.cardShadow
import io.github.itsayyy.eventlottery.card.fitTitle
import io.github.itsayyy.eventlottery.card.paintRing
import io.github.itsayyy.eventlottery.card.rimWidth
import io.github.itsayyy.eventlottery.card.spadeAt
import io.github.itsayyy.eventlottery.card.spadePath
import io.github.itsayyy.eventlottery.theme.Lottery
import io.github.itsayyy.eventlottery.theme.TitleFont
import kotlin.math.min

/**
 * What's on the other side of the card: an ace for someone who got a spot, and the same spade as only an outline for
 * someone who didn't. The event's name is in the middle. Screen readers skip it, because the big words say it.
 */
@Composable
internal fun ResultCard(hasSpot: Boolean, eventName: String, width: Dp, modifier: Modifier = Modifier) {
    val paper = Lottery.colors.cardFace
    val measurer = rememberTextMeasurer()
    val unit = width / CARD_WIDTH
    val shape = RoundedCornerShape(unit * CORNER)
    Spacer(
        modifier
            .size(width, unit * CARD_HEIGHT)
            .cardShadow(unit, shape, joined = false)
            .drawWithCache {
                val scale = unit.toPx()
                val spade = spadePath()
                val ink = if (hasSpot) Burgundy else Blue
                val picture = Picture(scale)
                val bigSpade = spade.spadeAt(picture.x(25f), picture.y(68f), picture.size(200f))
                val name = eventName.onTheSpade(measurer, if (hasSpot) paper else ink, largest = if (hasSpot) 35f else 28f, picture)
                val letter = measurer.letter("A", 3.1f * scale, ink)
                val middle = 3.4f * scale
                val cornerSpade = if (hasSpot) {
                    spade.spadeAt(middle - 1.15f * scale, 4.96f * scale, 2.3f * scale)
                } else {
                    spade.spadeAt(middle - 1.38f * scale, 2.12f * scale, 2.77f * scale)
                }
                onDrawBehind {
                    drawRoundRect(paper, cornerRadius = CornerRadius(CORNER * scale))
                    paintRing(rimWidth(scale), inside = false, radius = CORNER * scale, color = Color(0x473C280F))
                    if (hasSpot) drawAce(bigSpade, ink, paper, picture) else drawPath(bigSpade, ink, style = Stroke(picture.size(4.4f)))
                    name.forEach { (line, topLeft) -> drawText(line, topLeft = topLeft) }
                    for (turned in listOf(0f, 180f)) {
                        rotate(turned) {
                            if (hasSpot) {
                                drawText(letter, topLeft = Offset(middle - letter.size.width / 2f, 4.34f * scale - letter.firstBaseline))
                                drawPath(cornerSpade, ink)
                            } else {
                                drawPath(cornerSpade, ink, style = Stroke(0.25f * scale))
                            }
                        }
                    }
                }
            },
    )
}

/** A spade with a thin line inside it, like on a real ace. */
private fun DrawScope.drawAce(spade: Path, ink: Color, paper: Color, picture: Picture) {
    drawPath(spade, ink)
    clipPath(spade) {
        drawPath(spade, paper, style = Stroke(picture.size(14f)))
        drawPath(spade, ink, style = Stroke(picture.size(10f)))
    }
}

/** The part inside the card's border, laid out on 250 by 350. [scale] is one card unit in pixels. */
private class Picture(private val scale: Float) {
    fun size(size: Float) = size * 0.0936f * scale
    fun x(x: Float) = scale + size(x)
    fun y(y: Float) = 1.32f * scale + size(y)
}

private const val CORNER = 1.6f
private val Burgundy = Color(0xFF7B1E3A)
private val Blue = Color(0xFF2743C4)

/** With a density of 1, an sp is exactly one pixel. The words are part of the picture, so they don't grow with the phone's text. */
private val Pixels = Density(1f, 1f)

private fun TextMeasurer.letter(text: String, size: Float, ink: Color): TextLayoutResult =
    with(Pixels) { measure(text, TextStyle(ink, size.toSp(), fontFamily = TitleFont), softWrap = false, maxLines = 1, density = Pixels) }

/** The event's name in the widest part of the spade, as big as fits there. */
private fun String.onTheSpade(measurer: TextMeasurer, ink: Color, largest: Float, picture: Picture): List<Pair<TextLayoutResult, Offset>> {
    val title = fitTitle(this, maxWidth = 128f, largest = largest, smallest = 9f) { measurer.letter(it, 100f, ink).size.width / 100f }
    fun below(index: Int) = (index - (title.lines.size - 1) / 2f) * title.size * LINE
    // The spade gets narrow towards the top, so a line up there has less room.
    val size = title.size * title.lines.indices.minOf { index ->
        val room = 128f - 1.8f * (-below(index) - 8).coerceAtLeast(0f)
        min(1f, room / (measurer.letter(title.lines[index], 100f, ink).size.width / 100f * title.size))
    }
    return title.lines.mapIndexed { index, text ->
        val line = measurer.letter(text, picture.size(size), ink)
        val baseline = 180.5f + (index - (title.lines.size - 1) / 2f) * size * LINE
        line to Offset(picture.x(125f) - line.size.width / 2f, picture.y(baseline) - line.firstBaseline)
    }
}

private const val LINE = 1.06f
