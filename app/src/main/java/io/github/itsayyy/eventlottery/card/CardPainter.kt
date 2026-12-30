package io.github.itsayyy.eventlottery.card

import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.itsayyy.eventlottery.theme.ReadingFont
import io.github.itsayyy.eventlottery.theme.TitleFont
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val CORNER_RADIUS = 1.6f
private const val BORDER = 1f

/** The picture on a card with no poster is laid out 250 by 350, then cropped to the picture area. */
private const val PICTURE_UNIT = PICTURE_HEIGHT / 350f
private const val PICTURE_LEFT = BORDER + (PICTURE_WIDTH - 250f * PICTURE_UNIT) / 2

/**
 * Draws one card. Shapes and text are worked out once here, and only the light is worked out again
 * on every frame.
 */
internal class CardPainter(
    private val face: CardFace,
    private val cardColor: Color,
    private val textMeasurer: TextMeasurer,
    private val scope: CacheDrawScope,
    /** The size of one card unit in pixels. */
    private val unit: Float,
    /** Shows the whole poster and nothing else, on a card that has the poster's shape. */
    private val wholePoster: Boolean = false,
) {
    private val isFoil = face.foil != null
    private val showsCorners = face.showsCorners && !wholePoster
    private val card = Rect(Offset.Zero, scope.size)
    private val cardOutline = roundRect(card, CORNER_RADIUS)
    private val pictureArea = Rect(BORDER * unit, BORDER * unit, card.width - BORDER * unit, card.height - BORDER * unit)
    private val pictureOutline = roundRect(pictureArea, if (isFoil) 0.7f else 0.8f)
    private val spade = spadePath()

    private val foil = Brush.verticalGradient(listOf(CardColors.foilTop, CardColors.foilBottom), endY = card.height)
    private val foilUpsideDown = Brush.verticalGradient(listOf(CardColors.foilBottom, CardColors.foilTop), endY = card.height)
    private val foilSpades = if (isFoil) foilSpades(spade, unit, card.width / unit, card.height / unit) else null
    private val foilEdges = face.foil?.takeUnless { showsCorners }?.let {
        foilEdges(it, spade, unit, card.width / unit, card.height / unit)
    }

    private val corner = if (showsCorners) Corner() else null
    private val bigSpade = (face.picture as? CardPicture.Spade)?.position?.let {
        spade.leaningSpade(pictureX(it.x), pictureY(it.y), it.size * PICTURE_UNIT * unit, it.degrees)
    }
    private val words = (face.picture as? CardPicture.Spade)?.let(::layOutWords).orEmpty()

    fun paint(on: DrawScope, lightPosition: Offset, lightStrength: Float, cornerStrength: Float = 1f) = with(on) {
        paintBorder()
        clipPath(pictureOutline) { paintPicture() }
        if (isFoil && lightStrength > 0f) paintLight(lightPosition, lightStrength)
        // The words, corners and foil edges go on after the light, so it never covers them.
        words.forEach { drawText(it.layout, topLeft = it.topLeft) }
        corner?.let { faded(cornerStrength) { paintCorners(it) } }
        foilEdges?.let { drawPath(it, CardColors.onFoil) }
    }

    private fun DrawScope.paintBorder() {
        if (isFoil) {
            drawPath(cardOutline, foil)
            paintRing(width = 0.13f * unit, inside = true, radius = CORNER_RADIUS * unit, color = CardColors.foilEdge)
        } else {
            drawPath(cardOutline, cardColor)
            paintRing(width = rimWidth(unit), inside = false, radius = CORNER_RADIUS * unit, color = CardColors.rim)
        }
    }

    private fun DrawScope.paintPicture() {
        when (val picture = face.picture) {
            is CardPicture.Spade -> {
                drawRect(CardColors.table)
                bigSpade?.let { drawPath(it, if (isFoil) CardColors.joinedSpade else CardColors.spade) }
            }
            is CardPicture.Poster -> {
                drawRect(picture.background)
                paintPoster(picture)
            }
        }
    }

    private fun DrawScope.paintPoster(poster: CardPicture.Poster) {
        val image = poster.image
        if (wholePoster) {
            return drawImage(
                image = image,
                dstOffset = IntOffset(pictureArea.left.roundToInt(), pictureArea.top.roundToInt()),
                dstSize = IntSize(pictureArea.width.roundToInt(), pictureArea.height.roundToInt()),
                filterQuality = FilterQuality.Medium,
            )
        }
        val rect = poster.placement.rectFor(image.width.toFloat(), image.height.toFloat(), poster.corners)
        drawImage(
            image = image,
            dstOffset = IntOffset(
                (pictureArea.left + rect.left * unit).roundToInt(),
                (pictureArea.top + rect.top * unit).roundToInt(),
            ),
            dstSize = IntSize((rect.width * unit).roundToInt(), (rect.height * unit).roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
    }

    /** One soft band and a glow over the whole card, and the little spades close to the light. */
    private fun DrawScope.paintLight(position: Offset, strength: Float) {
        val centre = Offset(position.x * card.width, position.y * card.height)
        clipPath(cardOutline) {
            drawRect(band(position.x), alpha = 0.8f * strength, blendMode = BlendMode.Overlay)
            drawRect(
                Brush.radialGradient(
                    0f to Color(0x9EFFECF1),
                    8f / 17f to Color(0x33FFD6E0),
                    1f to Color(0x00FFD6E0),
                    center = centre,
                    radius = 17f * unit,
                ),
                alpha = strength,
                blendMode = BlendMode.Overlay,
            )
            foilSpades?.let {
                drawPath(
                    it,
                    Brush.radialGradient(
                        0f to Color(0xFFFF9DB8),
                        4f / 11.5f to Color(0xCCFF9DB8),
                        1f to Color(0x00FF9DB8),
                        center = centre,
                        radius = 11.5f * unit,
                    ),
                    alpha = 0.7f * strength,
                    // Phones older than Android 10 can't do the brighter one.
                    blendMode = if (BlendMode.ColorDodge.isSupported()) BlendMode.ColorDodge else BlendMode.Overlay,
                )
            }
        }
    }

    /** The band is 2.6 cards wide and slides across as the finger moves sideways. */
    private fun band(across: Float): Brush {
        val width = 2.6f * card.width
        val left = (card.width - width) * (1 - across)
        val centre = Offset(left + width / 2, card.height / 2)
        val direction = Offset(sin(BAND_ANGLE), -cos(BAND_ANGLE))
        val reach = (width * direction.x + card.height * direction.y) / 2
        return Brush.linearGradient(
            0.41f to Color(0x00FF96B4),
            0.47f to Color(0x80FF96B4),
            0.50f to Color(0xD9FFF4F7),
            0.53f to Color(0x80FF96B4),
            0.59f to Color(0x00FF96B4),
            start = centre - direction * reach,
            end = centre + direction * reach,
        )
    }

    /** Everything in it fades as one, so the parts that lie on top of each other don't show through. */
    private fun DrawScope.faded(strength: Float, paint: DrawScope.() -> Unit) {
        if (strength >= 1f) return paint()
        drawIntoCanvas { canvas ->
            canvas.saveLayer(card, Paint().apply { alpha = strength })
            paint()
            canvas.restore()
        }
    }

    private fun DrawScope.paintCorners(corner: Corner) {
        paintCorner(corner, foil)
        // The bottom corner is the top one turned around. Its foil is turned back, so it lines up with the border.
        rotate(180f, pivot = card.center) { paintCorner(corner, foilUpsideDown) }
    }

    private fun DrawScope.paintCorner(corner: Corner, foil: Brush) {
        if (isFoil) {
            corner.outline?.let { drawPath(it, CardColors.cornerOutline) }
            drawPath(corner.shape, foil)
        } else {
            drawPath(corner.shape, cardColor)
        }
        corner.words.forEach { drawText(it.layout, topLeft = it.topLeft) }
        drawPath(corner.spade, if (isFoil) CardColors.onFoil else CardColors.ink)
    }

    /** The top left corner: the number of spots and a spade, or a word and a spade once it's foil. */
    private inner class Corner {
        private val inset = if (isFoil) 0.95f else 0.9f
        private val width = if (isFoil) 5.3f else 5f
        private val height = if (isFoil) 7.3f else 7.1f
        private val centre = inset + width / 2

        val shape = cornerShape(grownBy = 0f)

        /** On dark blue the rose corner needs a thin light line to stand out. */
        val outline = if (isFoil && face.picture is CardPicture.Spade) cornerShape(grownBy = 0.13f) else null

        val words = when (face.foil) {
            null -> {
                val number = face.spots.toString()
                // Four digits don't fit at full size.
                val size = min(3.1f, 4.4f / widthAtSizeOne(number))
                listOf(centred(number, titleStyle(size * unit, CardColors.ink), baseline = 4.34f))
            }
            FoilWord.InDraw -> {
                val style = foilStyle(1.95f)
                listOf(centred("IN", style, baseline = 3.41f), centred("DRAW", style, baseline = 5.48f))
            }
            FoilWord.Picked -> listOf(centred("PICKED", foilStyle(1.62f), baseline = 3.33f))
            FoilWord.Going -> listOf(centred("GOING", foilStyle(1.62f), baseline = 3.33f))
        }

        val spade = when (face.foil) {
            null -> this@CardPainter.spade.spadeAt((centre - 1.15f) * unit, 4.96f * unit, 2.3f * unit)
            // Two short lines push the spade further down than one.
            FoilWord.InDraw -> this@CardPainter.spade.spadeAt((centre - 0.8f) * unit, 5.98f * unit, 1.6f * unit)
            FoilWord.Picked, FoilWord.Going ->
                this@CardPainter.spade.spadeAt((centre - 0.8f) * unit, 4.04f * unit, 1.6f * unit)
        }

        private fun foilStyle(size: Float) = titleStyle(size * unit, CardColors.onFoil).copy(
            shadow = Shadow(
                color = CardColors.foilTextShadow,
                offset = Offset(0f, 0.06f * unit),
                blurRadius = 0.23f * unit,
            ),
        )

        private fun centred(text: String, style: TextStyle, baseline: Float): PlacedText {
            val layout = textMeasurer.measure(text, style, maxLines = 1, softWrap = false, density = scope)
            return PlacedText(layout, Offset(centre * unit - layout.size.width / 2f, baseline * unit - layout.firstBaseline))
        }

        private fun cornerShape(grownBy: Float) = Path().apply {
            val area = Rect(
                left = (inset - grownBy) * unit,
                top = (inset - grownBy) * unit,
                right = (inset + width + grownBy) * unit,
                bottom = (inset + height + grownBy) * unit,
            )
            addRoundRect(RoundRect(area, bottomRight = CornerRadius((1.1f + grownBy) * unit)))
        }
    }

    /** The name, day and time on a card with no poster, stacked up from the bottom. */
    private fun layOutWords(picture: CardPicture.Spade): List<PlacedText> {
        val title = fitTitle(face.name, maxWidth = 181f, largest = 54f, smallest = 18f, ::widthAtSizeOne)
        val titleStyle = titleStyle(title.size * PICTURE_UNIT * unit, CardColors.name)
        val lines = title.lines.mapIndexed { index, line ->
            val linesBelow = title.lines.lastIndex - index
            pictureText(line, titleStyle, baseline = 258f - linesBelow * 1.13f * title.size, maxWidth = 200f)
        }
        // The day and time stop before the bottom right corner.
        val day = pictureText(picture.day, dateStyle(CardColors.name, FontWeight.Bold), baseline = 285f, maxWidth = 172f)
        val time = pictureText(picture.time, dateStyle(CardColors.time, FontWeight.SemiBold), baseline = 304f, maxWidth = 172f)
        return lines + day + time
    }

    private fun pictureText(text: String, style: TextStyle, baseline: Float, maxWidth: Float): PlacedText {
        val layout = textMeasurer.measure(
            text = text,
            style = style,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            softWrap = false,
            constraints = Constraints(maxWidth = (maxWidth * PICTURE_UNIT * unit).roundToInt()),
            density = scope,
        )
        return PlacedText(layout, Offset(pictureX(18f), pictureY(baseline) - layout.firstBaseline))
    }

    private fun pictureX(x: Float) = (PICTURE_LEFT + x * PICTURE_UNIT) * unit

    private fun pictureY(y: Float) = (BORDER + y * PICTURE_UNIT) * unit

    private fun widthAtSizeOne(text: String): Float {
        val style = titleStyle(MEASURING_SIZE, Color.Black)
        return textMeasurer.measure(text, style, maxLines = 1, softWrap = false, density = scope).size.width / MEASURING_SIZE
    }

    private fun titleStyle(pixels: Float, color: Color) = textStyle(TitleFont, pixels, color, FontWeight.Normal)

    private fun dateStyle(color: Color, weight: FontWeight) =
        textStyle(ReadingFont, 15f * PICTURE_UNIT * unit, color, weight)

    /** Text on a card is part of its picture, so it's sized in pixels and grows with the card only. */
    private fun textStyle(font: FontFamily, pixels: Float, color: Color, weight: FontWeight) =
        TextStyle(color = color, fontSize = with(scope) { pixels.toSp() }, fontFamily = font, fontWeight = weight)

    private fun roundRect(rect: Rect, radius: Float) = Path().apply {
        addRoundRect(RoundRect(rect, CornerRadius(radius * unit)))
    }

    private companion object {
        /** 118 degrees, turned clockwise from straight up. */
        const val BAND_ANGLE = 2.0594885f
        const val MEASURING_SIZE = 100f
    }
}

private class PlacedText(val layout: TextLayoutResult, val topLeft: Offset)
