package io.github.itsayyy.eventlottery.finding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.theme.Lottery

/** The blue table the card lies on, with a slightly curved edge at the bottom. */
@Composable
internal fun Table(height: Dp) {
    val blue = Lottery.colors.blueArea
    Box(
        Modifier.fillMaxWidth().height(height).drawWithCache {
            val curve = 34.dp.toPx()
            val shape = Path().apply {
                lineTo(size.width, 0f)
                lineTo(size.width, size.height - curve)
                arcTo(Rect(0f, size.height - 2 * curve, size.width, size.height), 0f, 180f, forceMoveTo = false)
                close()
            }
            onDrawBehind { drawPath(shape, blue) }
        },
    )
}

@Composable
internal fun PageButton(text: String, look: ButtonLook, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = Lottery.colors
    val (fill, ink) = when (look) {
        ButtonLook.Blue -> colors.blueButton to colors.onBlueButton
        ButtonLook.BlueOutline -> Color.Transparent to colors.blueText
        ButtonLook.Burgundy -> colors.burgundyButton to colors.onBurgundyButton
        ButtonLook.BurgundyOutline -> Color.Transparent to colors.burgundyText
        ButtonLook.Dark -> colors.text to colors.page
    }
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        enabled = enabled,
        shape = Lottery.shapes.button,
        // A button that's busy keeps its colours. Its text says what's going on.
        colors = ButtonDefaults.buttonColors(fill, ink, fill, ink),
        border = if (fill == Color.Transparent) BorderStroke(2.dp, ink) else null,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** Blue words that lead to another screen. */
@Composable
internal fun PageLink(text: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clickable(onClick = onClick), contentAlignment = Alignment.CenterStart) {
        Text(text, color = Lottery.colors.blueText, style = MaterialTheme.typography.labelLarge)
    }
}

/** The arrow and the cross, drawn with the same rounded lines. */
@Composable
internal fun LineIcon(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    points: List<List<Pair<Float, Float>>>,
    ink: Color = Lottery.colors.onArea,
) {
    IconButton(onClick, modifier.size(48.dp).semantics { contentDescription = description }, colors = IconButtonDefaults.iconButtonColors(contentColor = ink)) {
        Box(
            Modifier.size(28.dp).drawWithCache {
                val unit = size.width / 24
                val lines = Path().apply {
                    points.forEach { line ->
                        line.forEachIndexed { index, (x, y) -> if (index == 0) moveTo(x * unit, y * unit) else lineTo(x * unit, y * unit) }
                    }
                }
                onDrawBehind { drawPath(lines, ink, style = Stroke(2.3f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            },
        )
    }
}

internal val BackArrow = listOf(listOf(15f to 5f, 8f to 12f, 15f to 19f))
internal val Cross = listOf(listOf(5f to 5f, 19f to 19f), listOf(19f to 5f, 5f to 19f))

/** An icon made of thin lines, drawn from [lines] on a square of 24 by 24. */
@Composable
internal fun DrawnIcon(lines: Path, ink: Color, size: Dp, modifier: Modifier = Modifier, thickness: Float = 2f) = Canvas(modifier.size(size)) {
    scale(this.size.width / 24, pivot = Offset.Zero) {
        drawPath(lines, ink, style = Stroke(thickness, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

internal val PlusIcon = pathOf("M12 5v14M5 12h14")

/** Turns everything in it grey, for an event that was removed. */
internal fun Modifier.grey(): Modifier = drawWithCache {
    val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    // Room for the card's shadow, which falls outside of it.
    val margin = 40.dp.toPx()
    val area = Rect(-margin, -margin, size.width + margin, size.height + margin)
    onDrawWithContent {
        drawIntoCanvas { canvas ->
            canvas.saveLayer(area, paint)
            drawContent()
            canvas.restore()
        }
    }
}

/** A line between two parts of the page. */
@Composable
internal fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(Lottery.colors.line))
