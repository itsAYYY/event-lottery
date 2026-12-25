package io.github.itsayyy.eventlottery.card

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.theme.Lottery

/** A whole card in card units. Everything on it is measured in these, so it scales as one piece. */
const val CARD_WIDTH = 25.4f
const val CARD_HEIGHT = 35.4f

/**
 * An event as a playing card, [width] wide. The height follows, because every card has the same
 * proportions.
 *
 * Once the person has joined, the card turns to foil and [light] shines on it wherever they touch.
 * Pass your own light to call [CardLight.sweep] right after joining.
 */
@Composable
fun EventCard(
    face: CardFace,
    width: Dp,
    modifier: Modifier = Modifier,
    light: CardLight = rememberCardLight(),
) {
    val unit = width / CARD_WIDTH
    val shape = RoundedCornerShape(unit * CORNER_RADIUS)
    val cardColor = Lottery.colors.cardFace
    val textMeasurer = rememberTextMeasurer()
    val description =
        if (face.inDraw) stringResource(R.string.card_in_draw, face.name) else face.name

    Spacer(
        modifier
            .semantics {
                contentDescription = description
                role = Role.Image
            }
            .then(if (face.inDraw) Modifier.followedBy(light) else Modifier)
            .size(width, unit * CARD_HEIGHT)
            .graphicsLayer {
                rotationX = (0.5f - light.position.y) * 26f * light.tilt
                rotationY = (light.position.x - 0.5f) * 32f * light.tilt
                scaleX = 1f + 0.03f * light.tilt
                scaleY = scaleX
                // The view is measured from 70 card units away. Android counts that distance in 72nds.
                cameraDistance = size.width / CARD_WIDTH * 70f / 72f
            }
            .dropShadow(shape, cardShadow(unit, down = 0.35f, blur = 0.5f, strength = if (face.inDraw) 0.16f else 0.14f))
            .dropShadow(shape, cardShadow(unit, down = 1.2f, blur = 2.2f, strength = if (face.inDraw) 0.24f else 0.2f))
            .drawWithCache {
                val painter = CardPainter(face, cardColor, textMeasurer, this)
                onDrawBehind {
                    painter.paint(this, light.position, light.strength)
                }
            },
    )
}

private fun cardShadow(unit: Dp, down: Float, blur: Float, strength: Float) = Shadow(
    radius = unit * blur,
    color = Color(0xFF190C05).copy(alpha = strength),
    offset = DpOffset(x = 0.dp, y = unit * down),
)
