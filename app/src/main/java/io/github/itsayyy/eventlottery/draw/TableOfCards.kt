package io.github.itsayyy.eventlottery.draw

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.spadePath
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.parts.PersonCardPainter
import io.github.itsayyy.eventlottery.theme.Lottery
import io.github.itsayyy.eventlottery.theme.TitleFont
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The blue table with its curved edge. Cards that go off it slide away under the page. */
@Composable
private fun rememberTableShape() = with(LocalDensity.current) { 34.dp.toPx() }.let { curve ->
    remember(curve) {
        GenericShape { size, _ ->
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - curve)
            arcTo(Rect(0f, size.height - 2 * curve, size.width, size.height), 0f, 180f, forceMoveTo = false)
            close()
        }
    }
}

/** The cards need 364 units between the words and the edge of the table. With less room, all of them get smaller. */
internal fun shrinkingFor(height: Dp, wordsEnd: Dp, scale: Float): Float = min(1f, (height - wordsEnd) / scale.dp / 364)

/**
 * The cards, [scale] times as big as on a phone that's 412 wide. When the words at the top leave less room, all of it
 * gets smaller. A finger that slides along the cards lifts them.
 */
@Composable
internal fun TableOfCards(table: CardTable, people: List<Entry>, scale: Float, wordsEnd: Dp, height: Dp) {
    val density = LocalDensity.current
    val units = height / scale.dp
    val shrink = shrinkingFor(height, wordsEnd, scale)
    val pixels = scale * shrink * density.density
    val top = (units - TABLE_HEIGHT * shrink) * scale * density.density

    val back = rememberBackPicture(sharpness = table.fanSize * pixels)
    val faces = rememberFaces(people, sharpness = table.drawnSize * pixels, isBig = table.drawnSize >= 0.6f)
    val description = stringResource(R.string.draw_table)
    Canvas(
        Modifier
            .fillMaxSize()
            .clip(rememberTableShape())
            .background(Lottery.colors.blueArea)
            .semantics { contentDescription = description }
            .pointerInput(table, pixels, top) {
                awaitEachGesture {
                    fun onTable(at: Offset) = Offset((at.x - size.width / 2) / pixels + TABLE_WIDTH / 2, (at.y - top) / pixels)
                    table.touch(onTable(awaitFirstDown().position))
                    do {
                        val change = awaitPointerEvent().changes.first()
                        change.consume()
                        if (change.pressed) table.touch(onTable(change.position))
                    } while (change.pressed)
                    table.touch(null)
                }
            },
    ) {
        // The cards move without Compose seeing it. Reading the frame is what draws this again.
        if (table.frame < 0) return@Canvas
        withTransform({
            translate(size.width / 2 - TABLE_WIDTH / 2 * pixels, top)
            scale(pixels, pixels, Offset.Zero)
        }) {
            table.cards.forEach { drawCard(it, back, faces) }
        }
    }
}

private fun DrawScope.drawCard(card: TableCard, back: ImageBitmap, faces: Faces) = withTransform({
    translate(card.x + sin(card.angle) * card.lift, card.y - cos(card.angle) * card.lift)
    rotate(card.angle.toDegrees(), Offset.Zero)
    // A card that's turning over gets narrow in the middle of it.
    scale(max(0.02f, abs(cos(card.flip * PI.toFloat()))) * card.size, card.size, Offset.Zero)
}) {
    drawSmallCard(if (card.flip > 0.5f) faces.of(card) else back)
}

/** Everyone's card, painted the first time it turns over. */
private class Faces(
    private val names: Map<String, String>,
    private val measurer: TextMeasurer,
    private val density: Density,
    private val paper: Color,
    private val sharpness: Float,
    private val isBig: Boolean,
) {
    private val painted = mutableMapOf<String, ImageBitmap>()

    fun of(card: TableCard): ImageBitmap {
        // A card without a name has a spade.
        val name = if (card.isTiny) "" else names[card.who].orEmpty()
        return painted.getOrPut(if (card.isTiny) "" else card.who) {
            smallCardPicture(sharpness, density) { with(PersonCardPainter(name, isBig, paper, measurer, sharpness)) { paint() } }
        }
    }
}

@Composable
private fun rememberFaces(people: List<Entry>, sharpness: Float, isBig: Boolean): Faces {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val paper = Lottery.colors.cardFace
    return remember(people, measurer, density, paper, sharpness) {
        // On a small card the first name would be too tiny to read. The list has all of it.
        Faces(people.associate { it.userId to it.name }, measurer, density, paper, sharpness, isBig)
    }
}

/** "Everyone gets a spot." comes down like a stamp, and spades fly off. */
@Composable
internal fun Cheer(scale: Float, moves: Boolean, modifier: Modifier) {
    val landing = remember { Animatable(if (moves) 0f else 1f) }
    val thrown = remember { Thrown(Random.Default) }
    val spade = remember { spadePath() }
    var frame by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        if (!moves) return@LaunchedEffect
        landing.animateTo(1f, tween(200, easing = CubicBezierEasing(0.6f, 0f, 0.9f, 0.6f)))
        thrown.throwSpades(22, 800f)
        var last = withFrameNanos { it }
        while (!thrown.isEmpty) {
            val now = withFrameNanos { it }
            thrown.step(min(50f, (now - last) / 1_000_000f))
            last = now
            frame++
        }
    }
    Box(modifier, Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            if (frame < 0) return@Canvas
            val pixels = scale * density
            withTransform({
                translate(size.width / 2, size.height / 2)
                scale(pixels, pixels, Offset.Zero)
            }) { with(thrown) { draw(spade) } }
        }
        Text(
            stringResource(R.string.draw_everyone_in),
            Modifier.graphicsLayer {
                alpha = (landing.value / 0.7f).coerceAtMost(1f)
                scaleX = 2.1f - 1.1f * landing.value
                scaleY = scaleX
                rotationZ = -3 * (1 - landing.value)
            },
            style = TextStyle(Lottery.colors.onArea, with(LocalDensity.current) { (42 * scale).dp.toSp() }, fontFamily = TitleFont),
            maxLines = 1,
            softWrap = false,
        )
    }
}
