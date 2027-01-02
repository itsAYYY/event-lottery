package io.github.itsayyy.eventlottery.parts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.card.cardShadow
import io.github.itsayyy.eventlottery.card.paintRing
import io.github.itsayyy.eventlottery.card.rimWidth
import io.github.itsayyy.eventlottery.card.spadeAt
import io.github.itsayyy.eventlottery.card.spadePath
import io.github.itsayyy.eventlottery.theme.Lottery
import io.github.itsayyy.eventlottery.theme.ReadingFont
import io.github.itsayyy.eventlottery.theme.TitleFont

/** The first letters of someone's first and last name, like "AK". Empty for someone without a name. */
fun initialsOf(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    val ends = if (words.size > 1) listOf(words.first(), words.last()) else words
    // Some letters are two Chars long, so this takes whole ones.
    return ends.joinToString("") { String(Character.toChars(it.codePointAt(0))) }.uppercase()
}

/**
 * Someone as a playing card, the way they look when names are drawn: their initials, and on a big one also
 * their first name and a spade in two corners. Someone without a name gets a spade.
 *
 * It's a picture, so it doesn't grow with the phone's text size. Screen readers skip it, so say the name next to it.
 */
@Composable
fun PersonCard(name: String, width: Dp, modifier: Modifier = Modifier, isBig: Boolean = false) {
    val paper = Lottery.colors.cardFace
    val measurer = rememberTextMeasurer()
    val unit = width / WIDTH
    Spacer(
        modifier
            .size(width, unit * HEIGHT)
            // Shadows are measured in the units of an event's card, which is 25.4 of them wide.
            .cardShadow(width / 25.4f, RoundedCornerShape(unit * cornerOf(isBig)), joined = false)
            .drawWithCache {
                val painter = PersonCardPainter(name, isBig, paper, measurer, unit = size.width / WIDTH)
                onDrawBehind { with(painter) { paint() } }
            },
    )
}

/**
 * Draws someone's card on a canvas that's 70 by 98 units, with [unit] pixels for each. The draw uses it to paint each
 * card once, because there can be more than a hundred on its table.
 */
internal class PersonCardPainter(name: String, private val isBig: Boolean, private val paper: Color, measurer: TextMeasurer, private val unit: Float) {
    private val corner = cornerOf(isBig) * unit
    private val initials = initialsOf(name)
    private val letters = measurer.fit(initials, TextStyle(Burgundy, fontFamily = TitleFont), if (isBig) 33f else 37f, WIDTH - 14, unit)
    private val firstName = measurer.fit(
        name.trim().substringBefore(' '),
        TextStyle(Ink, fontFamily = ReadingFont, fontWeight = FontWeight.Bold),
        10.5f,
        WIDTH - 12,
        unit,
    )
    private val bigSpade = spadePath().spadeAt(15f, if (isBig) 27f else 29f, 40f).scaled(unit)
    private val topSpade = spadePath().spadeAt(5f, 7f, 10f).scaled(unit)

    fun DrawScope.paint() {
        drawRoundRect(paper, cornerRadius = CornerRadius(corner))
        paintRing(rimWidth(unit), inside = true, radius = corner, color = Color(0x593C280F))
        if (initials.isEmpty()) {
            drawPath(bigSpade, Burgundy)
        } else {
            drawText(letters, topLeft = Offset(size.width / 2 - letters.size.width / 2f, middleOf(isBig) * unit - letters.size.height / 2f))
        }
        if (isBig) {
            drawText(firstName, topLeft = Offset(size.width / 2 - firstName.size.width / 2f, 71f * unit - firstName.size.height / 2f))
            drawPath(topSpade, Burgundy)
            rotate(180f) { drawPath(topSpade, Burgundy) }
        }
    }
}

private fun cornerOf(isBig: Boolean) = if (isBig) 5f else 9f

private const val WIDTH = 70f
private const val HEIGHT = 98f
private val Burgundy = Color(0xFF7B1E3A)
private val Ink = Color(0xFF1E1B18)

private fun middleOf(isBig: Boolean) = if (isBig) 46f else 49f

private fun Path.scaled(by: Float) = apply { transform(Matrix().apply { scale(by, by) }) }

/** [text] in card units, smaller when it would be wider than [room]. */
private fun TextMeasurer.fit(text: String, style: TextStyle, size: Float, room: Float, scale: Float): TextLayoutResult {
    // With a density of 1, an sp is exactly one pixel, whatever the phone's text size is.
    val pixels = Density(1f, 1f)
    fun at(size: Float) = with(pixels) { measure(text, style.copy(fontSize = (size * scale).toSp()), softWrap = false, maxLines = 1, density = pixels) }
    val natural = at(size)
    val widest = room * scale
    return if (natural.size.width <= widest) natural else at(size * widest / natural.size.width)
}

/**
 * Someone in a list: their small card, their name, and what's worth knowing about them. [important] is for one
 * line that has to stand out. [end] goes next to it, or under it when there's no room. When [name] is only words
 * like "No name yet", give an empty [cardName], so the card gets a spade instead of their initials.
 */
@Composable
fun PersonRow(
    name: String,
    details: List<String> = emptyList(),
    important: String? = null,
    modifier: Modifier = Modifier,
    cardName: String = name,
    end: (@Composable () -> Unit)? = null,
) {
    WithEnd(
        end,
        underneathFrom = 52.dp,
        modifier.fillMaxWidth().padding(vertical = 12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PersonCard(cardName, 38.dp)
            Column(Modifier.weight(1f, fill = false)) {
                Text(breakableName(name), style = MaterialTheme.typography.titleMedium)
                details.forEach { Text(it, color = Lottery.colors.quietText, style = MaterialTheme.typography.bodySmall) }
                if (important != null) {
                    Text(important, color = Lottery.colors.burgundyText, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
