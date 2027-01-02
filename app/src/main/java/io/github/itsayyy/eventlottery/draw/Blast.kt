package io.github.itsayyy.eventlottery.draw

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** How hard the two big hits land. At 1 they were a bit too intense, so everything in them is 10% smaller. */
internal const val POP = 0.9f

internal enum class BlastColor(val spikes: List<Color>, val secondRing: Color) {
    Rose(listOf(Color(0xFFC92C60), Color(0xFFFF8A78), Color(0xFFFFFBF4)), Color(0xFFFFB9CA)),
    Royal(listOf(Color(0xFF2743C4), Color(0xFF8DA0F5), Color(0xFFFFFBF4)), Color(0xFFA9B7F3)),
}

/**
 * The hit: hard spikes, two rings and lines that shoot out, all gone in half a second. Soft light alone doesn't feel
 * like a hit. Everything is measured from the middle of the card.
 */
internal class Blast(random: Random) {
    private val spikes = List(SPIKES) { if (it % 2 == 1) 0.5f + random.nextFloat() * 0.12f else 0.85f + random.nextFloat() * 0.4f }
    private val lines = List(LINES) {
        Line(
            degrees = (it / LINES.toFloat() + (random.nextFloat() - 0.5f) * 0.025f) * 360,
            width = 3 + random.nextFloat() * 8,
            delay = random.nextFloat() * 60,
            reach = 0.8f + random.nextFloat() * 0.5f,
        )
    }
    private val shape = Path()

    private class Line(val degrees: Float, val width: Float, val delay: Float, val reach: Float)

    /** [age] is the time since the hit, in milliseconds. */
    fun DrawScope.draw(age: Float, color: BlastColor) {
        if (age < 0 || age > LENGTH) return
        scale(POP, Offset.Zero) {
            color.spikes.forEachIndexed { layer, ink -> drawSpikes(age - layer * 12, ink, share = listOf(1f, 0.78f, 0.58f)[layer]) }
            drawRing(age, Color(0xFFFFFBF4), width = 40f)
            drawRing(age - 80, color.secondRing, width = 22f)
            lines.forEach { drawLine(it, age) }
        }
    }

    /** A star that grows, while a hole with the same spikes grows in it and eats it up. */
    private fun DrawScope.drawSpikes(age: Float, ink: Color, share: Float) {
        val reach = (120 + 640 * quick(age / 170)) * share
        val hole = reach * ((age - 60) / 170).coerceIn(0f, 1.3f)
        if (hole > reach * 1.25f) return
        shape.rewind()
        shape.fillType = PathFillType.EvenOdd
        shape.addStar(reach)
        if (hole > 1) shape.addStar(hole)
        drawPath(shape, ink)
    }

    private fun Path.addStar(reach: Float) {
        spikes.forEachIndexed { index, length ->
            val angle = index / SPIKES.toFloat() * 2 * PI.toFloat()
            val x = cos(angle) * reach * length
            val y = sin(angle) * reach * length * 1.25f
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private fun DrawScope.drawRing(age: Float, ink: Color, width: Float) {
        val grown = quick(age / 380)
        if (age <= 0 || grown >= 1) return
        val across = 70 + 480 * grown
        val down = 90 + 600 * grown
        drawOval(ink, Offset(-across, -down), Size(2 * across, 2 * down), style = Stroke(width * (1 - grown) + 0.5f))
    }

    private fun DrawScope.drawLine(line: Line, age: Float) {
        val out = quick((age - line.delay) / 330)
        if (out <= 0 || out >= 1) return
        val from = 640 * out * line.reach
        val to = from + 260 * (1 - out)
        val half = line.width * (1 - out)
        shape.rewind()
        shape.fillType = PathFillType.NonZero
        shape.moveTo(from, 0f)
        shape.lineTo(to, -half)
        shape.lineTo(to + 14, 0f)
        shape.lineTo(to, half)
        shape.close()
        rotate(line.degrees, Offset.Zero) { drawPath(shape, Color(0xFFFFFBF4)) }
    }

    companion object {
        const val LENGTH = 480f
        private const val SPIKES = 44
        private const val LINES = 30
    }
}

/** Fast at first, then slower and slower. */
internal fun quick(share: Float): Float = 1 - (1 - share.coerceIn(0f, 1f)).pow(3)
