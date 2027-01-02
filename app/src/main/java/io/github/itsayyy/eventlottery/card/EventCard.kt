package io.github.itsayyy.eventlottery.card

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.lerp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.theme.Lottery

/** A whole card in card units. Everything on it is measured in these, so it scales as one piece. */
const val CARD_WIDTH = 25.4f
const val CARD_HEIGHT = 35.4f

/**
 * An event as a playing card, [width] wide. The height follows, because every card has the same
 * proportions.
 *
 * With a word in [CardFace.foil], the card turns to foil and [light] shines on it wherever they touch.
 * Pass your own light to call [CardLight.sweep] right after joining.
 *
 * [cornerStrength] goes from 1 down to 0, where the corners are clear and the poster under them shows. It's
 * only read while drawing, so it can change on every frame.
 */
@Composable
fun EventCard(
    face: CardFace,
    width: Dp,
    modifier: Modifier = Modifier,
    light: CardLight = rememberCardLight(),
    cornerStrength: () -> Float = { 1f },
) {
    val unit = width / CARD_WIDTH
    CardSurface(face, unit, DpSize(width, unit * CARD_HEIGHT), wholePoster = 0f, light, modifier, cornerStrength)
}

/**
 * The same card in the shape of its poster, so all of the poster shows. Get [size] from [wholePosterSize].
 * [unit] is the size of one card unit, so the border matches the normal cards next to it.
 */
@Composable
fun WholePosterCard(
    face: CardFace,
    unit: Dp,
    size: DpSize,
    modifier: Modifier = Modifier,
    light: CardLight = rememberCardLight(),
) = CardSurface(face, unit, size, wholePoster = 1f, light, modifier)

/**
 * A card on its way from its own shape to the poster's, or back. At an [openness] of 0 it looks like an [EventCard], and
 * at 1 like a [WholePosterCard] of this [size].
 */
@Composable
internal fun OpeningCard(face: CardFace, unit: Dp, size: DpSize, openness: Float, modifier: Modifier = Modifier) =
    CardSurface(face, unit, lerp(DpSize(unit * CARD_WIDTH, unit * CARD_HEIGHT), size, openness), openness, rememberCardLight(), modifier)

/** The biggest card with a poster of these proportions that fits in [room], border included. */
fun wholePosterSize(posterWidth: Int, posterHeight: Int, unit: Dp, room: DpSize): DpSize {
    val border = unit * (CARD_WIDTH - PICTURE_WIDTH)
    val ratio = posterWidth.toFloat() / posterHeight
    val height = minOf(room.height, (room.width - border) / ratio + border)
    return DpSize((height - border) * ratio + border, height)
}

@Composable
private fun CardSurface(
    face: CardFace,
    unit: Dp,
    size: DpSize,
    wholePoster: Float,
    light: CardLight,
    modifier: Modifier,
    cornerStrength: () -> Float = { 1f },
) {
    val cardColor = Lottery.colors.cardFace
    val textMeasurer = rememberTextMeasurer()
    val isFoil = face.foil != null
    val description = when (face.foil) {
        null -> face.name
        FoilWord.InDraw -> stringResource(R.string.card_in_draw, face.name)
        FoilWord.Picked -> stringResource(R.string.card_picked, face.name)
        FoilWord.Going -> stringResource(R.string.card_going, face.name)
    }

    Spacer(
        modifier
            .semantics {
                contentDescription = description
                role = Role.Image
            }
            .then(if (isFoil) Modifier.followedBy(light) else Modifier)
            .size(size)
            .graphicsLayer {
                rotationX = (0.5f - light.position.y) * 26f * light.tilt
                rotationY = (light.position.x - 0.5f) * 32f * light.tilt
                scaleX = 1f + 0.03f * light.tilt
                scaleY = scaleX
                // The view is measured from 70 card units away. Android counts that distance in 72nds.
                cameraDistance = unit.toPx() * 70f / 72f
            }
            .cardShadow(unit, RoundedCornerShape(unit * CORNER_RADIUS), joined = isFoil)
            .drawWithCache {
                val painter = CardPainter(face, cardColor, textMeasurer, this, unit.toPx(), wholePoster)
                onDrawBehind {
                    painter.paint(this, light.position, light.strength, cornerStrength())
                }
            },
    )
}
