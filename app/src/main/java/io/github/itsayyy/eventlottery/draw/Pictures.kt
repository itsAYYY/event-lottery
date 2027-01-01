package io.github.itsayyy.eventlottery.draw

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import io.github.itsayyy.eventlottery.card.rememberCardBackPainter

// The draw and the result move so many cards at once that drawing each one from its shapes is too slow. So each
// kind of card is painted once into a picture, and only the picture moves.

/** How big a card is on the draw's table and in the trick, before it's made bigger or smaller. */
internal const val SMALL_CARD_WIDTH = 70f
internal const val SMALL_CARD_HEIGHT = 98f

/** Empty space around a card in its picture. Without it, a turned card has jagged edges. */
private const val MARGIN = 1f

internal fun paintedPicture(size: IntSize, density: Density, paint: DrawScope.() -> Unit): ImageBitmap {
    val picture = ImageBitmap(size.width, size.height)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture), Size(size.width.toFloat(), size.height.toFloat()), paint)
    return picture
}

/** A picture of one small card, [sharpness] pixels for each unit. Draw it with [drawSmallCard]. */
internal fun smallCardPicture(sharpness: Float, density: Density, paint: DrawScope.() -> Unit): ImageBitmap {
    val width = ((SMALL_CARD_WIDTH + 2 * MARGIN) * sharpness).toInt()
    val height = ((SMALL_CARD_HEIGHT + 2 * MARGIN) * sharpness).toInt()
    return paintedPicture(IntSize(width, height), density) { inset(MARGIN * sharpness) { paint() } }
}

/** The back of a small card, as a picture. */
@Composable
internal fun rememberBackPicture(sharpness: Float): ImageBitmap {
    val painter = rememberCardBackPainter()
    val density = LocalDensity.current
    return remember(painter, sharpness, density) {
        smallCardPicture(sharpness, density) { with(painter) { draw(size) } }
    }
}

/** Draws a [smallCardPicture] around the middle of the canvas. */
internal fun DrawScope.drawSmallCard(picture: ImageBitmap) =
    drawStretched(picture, SMALL_CARD_WIDTH + 2 * MARGIN, SMALL_CARD_HEIGHT + 2 * MARGIN)

/** Draws [picture] around the point where the canvas starts, [width] by [height]. */
internal fun DrawScope.drawStretched(
    picture: ImageBitmap,
    width: Float,
    height: Float,
    alpha: Float = 1f,
    blendMode: BlendMode = BlendMode.SrcOver,
) = withTransform({
    translate(-width / 2, -height / 2)
    scale(width / picture.width, height / picture.height, pivot = Offset.Zero)
}) {
    drawImage(picture, alpha = alpha, blendMode = blendMode)
}

/** The flames, from pale to deep rose. Soft round dots that add light where they overlap. */
internal fun flamePictures(density: Density): List<ImageBitmap> =
    listOf(Color(0xFFFFD6BE), Color(0xFFFF7A4E), Color(0xFFEE3048), Color(0xFF800C38)).map { color ->
        paintedPicture(IntSize(64, 64), density) {
            drawRect(
                Brush.radialGradient(0f to color, 0.35f to color.copy(alpha = 0.55f), 1f to color.copy(alpha = 0f), center = Offset(32f, 32f), radius = 32f),
            )
        }
    }

/** The cream front of a small card, which everything else on it is drawn on. */
internal fun DrawScope.drawPaper(paper: Color) {
    val unit = size.width / SMALL_CARD_WIDTH
    val corner = CornerRadius(5f * unit)
    drawRoundRect(paper, cornerRadius = corner, style = Fill)
    val line = 0.6f * unit
    drawRoundRect(
        Color(0x663C280F),
        topLeft = Offset(line / 2, line / 2),
        size = Size(size.width - line, size.height - line),
        cornerRadius = corner,
        style = Stroke(line),
    )
}
