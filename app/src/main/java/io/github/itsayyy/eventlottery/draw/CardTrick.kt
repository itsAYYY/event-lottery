package io.github.itsayyy.eventlottery.draw

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** The pictures that the trick moves around. [flames] go from pale to dark. */
internal class TrickPictures(val back: ImageBitmap, val flames: List<ImageBitmap>)

/**
 * The magic trick before someone gets their card. Everyone's cards swirl in, spin faster and tighter, get sucked into
 * one point and blow up. One is left, and the rest burn away.
 *
 * It only knows how many [names] there were, so it can't look any different for someone who was picked. Everything is
 * measured from the middle of the card that's left.
 */
internal class CardTrick(names: Int, private val random: Random) {
    /** In a small draw there's one for each person: theirs, and the ones that burn. */
    private val cards = (names - 1).coerceIn(0, MOST_CARDS).let { count -> List(count) { TrickCard(it, count) } }
    private val flames = mutableListOf<Flame>()
    private var spin = 0f
    private val burnt = Path()

    /** Milliseconds since the first card came in. */
    var time = 0f
        private set

    val hasBlown: Boolean get() = time >= BLAST

    /** The one card that's left lies still, and the rest are still burning. */
    val isCardThere: Boolean get() = time >= BLAST + 1_200

    val isOver: Boolean get() = hasBlown && flames.isEmpty() && cards.all { it.burnt >= 1f }

    private inner class TrickCard(private val index: Int, count: Int) {
        val startAngle = index / max(1, count).toFloat() * 2 * PI.toFloat()
        val catchesFire = BLAST + 90 + random.nextFloat() * 520
        val edge = List(9) { around(12f) }
        var x = 0f
        var y = 0f
        var angle = 0f
        var size = 1.3f
        var burnt = 0f
        var heat = 0f
        private var speedX = 0f
        private var speedY = 0f
        private var turning = 0f

        fun swirl(near: Float, gulp: Float) {
            val arrived = quick((time - index * 42) / 480)
            val distance = (620 + (158 - 620) * arrived) * (1 - 0.93f * near.pow(2.6f))
            val now = startAngle + spin
            val left = 1 - gulp * gulp
            x = cos(now) * distance * 0.92f * left
            y = sin(now) * distance * 1.2f * left
            angle = now + PI.toFloat() / 2 + near * 2
            size = (1.25f + 0.5f * near) * left
        }

        fun blowUp() {
            val direction = startAngle + around(0.3f)
            val speed = (2300 + random.nextFloat() * 1300) * POP
            x = 0f
            y = 0f
            size = 0.7f
            speedX = cos(direction) * speed * 0.72f
            speedY = sin(direction) * speed * 1.2f
            turning = around(46f)
        }

        fun fly(seconds: Float) {
            val drag = exp(-seconds * 8)
            speedX *= drag
            speedY = speedY * drag - 170 * seconds
            turning *= drag
            x += speedX * seconds
            y += speedY * seconds
            angle += turning * seconds
            size += (1.5f - size) * min(1f, seconds * 14)
            if (time > catchesFire && burnt < 1) burn(seconds)
        }

        private fun burn(seconds: Float) {
            burnt = min(1f, burnt + seconds / 1.05f)
            heat += seconds * 88
            while (heat > 1) {
                heat--
                val across = around(SMALL_CARD_WIDTH) * size
                val down = (SMALL_CARD_HEIGHT * (0.5f - burnt) + around(16f)) * size
                val cos = cos(angle)
                val sin = sin(angle)
                flames += Flame(
                    x + across * cos - down * sin, y + across * sin + down * cos,
                    speedX * 0.3f + around(50f), speedY * 0.3f - 50 - random.nextFloat() * 130,
                    size = 34 + random.nextFloat() * 40, life = 0.4f + random.nextFloat() * 0.5f,
                )
                if (random.nextFloat() < 0.13f) {
                    flames += Flame(
                        x + across * cos, y + down,
                        around(120f), -120 - random.nextFloat() * 160,
                        size = 2.5f + random.nextFloat() * 3, life = 0.8f + random.nextFloat() * 0.9f, isEmber = true,
                    )
                }
            }
        }
    }

    private inner class Flame(
        var x: Float,
        var y: Float,
        private var speedX: Float,
        private var speedY: Float,
        val size: Float,
        private val life: Float,
        val isEmber: Boolean = false,
    ) {
        private val sway = random.nextFloat() * 6
        private var age = 0f

        /** From 0 when it's new to 1 when it's gone. */
        val share: Float get() = age / life
        val flicker: Float get() = sin(age * 30 + sway)

        /** False once it's gone. */
        fun rise(seconds: Float): Boolean {
            age += seconds
            val drag = exp(-seconds * if (isEmber) 1.2f else 2.6f)
            speedX = speedX * drag + sin(age * 9 + sway) * 60 * seconds
            speedY = speedY * drag - (if (isEmber) 40 else 260) * seconds
            x += speedX * seconds
            y += speedY * seconds
            return age < life
        }
    }

    /** A random number with zero in the middle, at most half of [width] away from it. */
    private fun around(width: Float) = (random.nextFloat() - 0.5f) * width

    /** How close it is to the moment when everything gets sucked in. */
    private val near: Float get() = ((time - 750) / (SUCK - 750)).coerceIn(0f, 1f)
    private val gulp: Float get() = if (hasBlown) 0f else ((time - SUCK) / 115).coerceIn(0f, 1f)

    fun step(milliseconds: Float) {
        val hadBlown = hasBlown
        time += milliseconds
        val seconds = milliseconds / 1_000
        when {
            !hasBlown -> {
                spin += seconds * (1.6f + 15 * near * near)
                cards.forEach { it.swirl(near, gulp) }
            }
            !hadBlown -> blowUp()
        }
        if (hasBlown) cards.forEach { it.fly(seconds) }
        flames.retainAll { it.rise(seconds) }
    }

    private fun blowUp() {
        cards.forEach { it.blowUp() }
        repeat((90 * POP).toInt()) { index ->
            val direction = random.nextFloat() * 2 * PI.toFloat()
            val speed = (500 + random.nextFloat() * 1900) * POP
            val x = cos(direction) * speed
            val y = sin(direction) * speed
            flames += Flame(0f, 0f, x, y, size = 30 + random.nextFloat() * 60, life = 0.35f + random.nextFloat() * 0.4f)
            if (index < 60) {
                flames += Flame(0f, 0f, x * 1.1f, y * 1.1f - 80, size = 3 + random.nextFloat() * 4, life = 0.9f + random.nextFloat() * 1.1f, isEmber = true)
            }
        }
    }

    /** How dark the screen gets: darker until the blast, and then slowly lighter. */
    val darkness: Float
        get() = 0.72f * if (hasBlown) (1 - (time - BLAST) / 1_700).coerceAtLeast(0f) else max(near * 0.55f, gulp).coerceAtMost(1f)

    /** [squeeze] makes the swirl smaller on a small phone. The blast is as big everywhere. */
    fun DrawScope.draw(pictures: TrickPictures, blast: Blast, squeeze: Float) = withTransform({
        if (!hasBlown) scale(squeeze, squeeze, Offset.Zero)
    }) {
        if (hasBlown) with(blast) { draw(time - BLAST, BlastColor.Rose) }
        if (gulp >= 1) {
            drawCircle(Color(0xFFFFFBF4), radius = 5f, center = Offset.Zero)
        } else {
            drawGlow(pictures)
            cards.forEach { if (it.burnt < 1) drawCard(it, pictures.back) }
        }
        flames.forEach { drawFlame(it, pictures) }
    }

    private fun DrawScope.drawGlow(pictures: TrickPictures) {
        if (hasBlown || near <= 0.3f) return
        val strength = ((near - 0.3f) * 1.1f).coerceAtMost(1f)
        val size = 260 + 300 * near
        drawStretched(pictures.flames[2], size, size, strength, BlendMode.Plus)
        drawStretched(pictures.flames[1], size / 2, size / 2, strength, BlendMode.Plus)
    }

    private fun DrawScope.drawCard(card: TrickCard, back: ImageBitmap) = withTransform({
        translate(card.x, card.y)
        rotate(card.angle * 180 / PI.toFloat(), Offset.Zero)
        scale(card.size, card.size, Offset.Zero)
    }) {
        if (card.burnt > 0) drawBurning(card, back) else drawSmallCard(back)
    }

    /** The fire eats the card from the bottom up. Its edge is ragged and dark, and it glows. */
    private fun DrawScope.drawBurning(card: TrickCard, back: ImageBitmap) {
        val fire = SMALL_CARD_HEIGHT * (0.5f - card.burnt)
        val points = card.edge.mapIndexed { index, bend ->
            Offset(SMALL_CARD_WIDTH * (index / 8f - 0.5f), fire + bend * min(1f, card.burnt * 5))
        }
        burnt.rewind()
        burnt.moveTo(-SMALL_CARD_WIDTH, -SMALL_CARD_HEIGHT)
        burnt.lineTo(SMALL_CARD_WIDTH, -SMALL_CARD_HEIGHT)
        burnt.lineTo(SMALL_CARD_WIDTH, points.last().y)
        points.asReversed().forEach { burnt.lineTo(it.x, it.y) }
        burnt.lineTo(-SMALL_CARD_WIDTH, points.first().y)
        burnt.close()
        clipPath(burnt) {
            drawSmallCard(back)
            val top = max(fire - 30, -SMALL_CARD_HEIGHT / 2)
            drawRect(
                Brush.verticalGradient(0f to Color(0x001E040C), 1f to Color(0xF21E040C), startY = fire - 30, endY = fire + 6),
                topLeft = Offset(-SMALL_CARD_WIDTH / 2, top),
                size = Size(SMALL_CARD_WIDTH, (fire + 14 - top).coerceAtLeast(0f)),
            )
        }
        burnt.rewind()
        points.forEachIndexed { index, point -> if (index == 0) burnt.moveTo(point.x, point.y) else burnt.lineTo(point.x, point.y) }
        drawPath(burnt, Color(0x8CFF5446), style = Stroke(7f, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
        drawPath(burnt, Color(0xF2FFCEB4), style = Stroke(2.4f, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
    }

    /** Flames are tall and thin, and get darker as they die. Embers are round and flicker. */
    private fun DrawScope.drawFlame(flame: Flame, pictures: TrickPictures) {
        val share = flame.share
        withTransform({ translate(flame.x, flame.y) }) {
            if (flame.isEmber) {
                val size = flame.size * (1 - share * 0.5f) * 2
                drawStretched(pictures.flames[1], size, size, (1 - share) * (0.6f + 0.4f * flame.flicker), BlendMode.Plus)
            } else {
                val size = flame.size * (1 - share * 0.75f)
                val height = size * (1.5f + share * 0.7f)
                val picture = pictures.flames[if (share < 0.1f) 0 else if (share < 0.42f) 1 else if (share < 0.72f) 2 else 3]
                withTransform({ translate(0f, -height * 0.12f) }) {
                    drawStretched(picture, size * 0.62f, height, (1 - share) * 0.55f, BlendMode.Plus)
                }
            }
        }
    }

    companion object {
        /** When everything gets sucked into one point. For a moment after that there's nothing. */
        private const val SUCK = 1_830f
        const val BLAST = 2_020f
        private const val MOST_CARDS = 14
    }
}
