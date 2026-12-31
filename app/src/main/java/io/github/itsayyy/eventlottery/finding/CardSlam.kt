package io.github.itsayyy.eventlottery.finding

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.card.CardLight
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.card.spadePath
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** How hard a card comes down. The very first join gets the grand one, because it would get old every time. */
enum class Slam(val milliseconds: Int, val spin: Float, val spades: Int, val reach: Float, val shake: Dp) {
    Grand(milliseconds = 820, spin = 720f, spades = 16, reach = 1f, shake = 6.dp),
    Big(milliseconds = 640, spin = 360f, spades = 10, reach = 0.9f, shake = 5.dp),
}

/**
 * Moves a card when its foil changes. Joining and accepting slam it down, and anything else changes it
 * quietly. Without animations, everything changes quietly.
 */
@Stable
class SlamState(firstFoil: FoilWord?, internal val light: CardLight) {
    /** What the card shows. It only changes while the card's back is towards you, so nobody sees it happen. */
    var foil by mutableStateOf(firstFoil)
        private set

    private val progress = Animatable(0f)
    /** From the hit at 0 until the last spade is gone at 1. */
    private val burst = Animatable(1f)
    private val shaking = Animatable(0f)
    private var kind by mutableStateOf(Slam.Big)
    private var spades by mutableStateOf(emptyList<FlyingSpade>())

    /** How far the hit pushes the whole page. */
    val shake: Dp get() = kind.shake * shaking.value

    /** Milliseconds since the card hit the table. It stops counting once the last spade is gone. */
    internal val sinceHit: Float get() = burst.value * BURST_MILLISECONDS

    internal val pose: Pose get() = poseAt(progress.value, kind)
    internal val hasBurst: Boolean get() = burst.value < 1f

    /** [beforeSlam] can bring the card into view first, because someone can join while reading further down. */
    suspend fun changeTo(newFoil: FoilWord?, chooseSlam: (FoilWord) -> Slam, beforeSlam: suspend () -> Unit) {
        if (newFoil == foil) return layFlat()
        val justJoined = foil == null && newFoil == FoilWord.InDraw
        val justAccepted = foil == FoilWord.Picked && newFoil == FoilWord.Going
        if (newFoil == null || !(justJoined || justAccepted) || !ValueAnimator.areAnimatorsEnabled()) {
            foil = newFoil
            layFlat()
            return
        }
        try {
            beforeSlam()
            slam(chooseSlam(newFoil), whenBackShows = { foil = newFoil })
        } finally {
            // Closing the page or undoing can stop this before the back shows.
            foil = newFoil
        }
    }

    /** Also ends a slam that was cut short, like by an undo. */
    private suspend fun layFlat() {
        progress.snapTo(0f)
        burst.snapTo(1f)
        shaking.snapTo(0f)
    }

    /** Slams the card down as it is. [whenBackShows] is the moment to change something nobody should see change. */
    suspend fun slam(slam: Slam, whenBackShows: () -> Unit = {}) {
        kind = slam
        spades = List(slam.spades) { FlyingSpade(it, slam) }
        coroutineScope {
            launch {
                snapshotFlow { pose.showsBack }.first { it }
                whenBackShows()
            }
            launch {
                delay((slam.milliseconds * HIT).toLong())
                launch { shaking.animateTo(0f, SHAKING) }
                burst.snapTo(0f)
                burst.animateTo(1f, tween(BURST_MILLISECONDS, easing = LinearEasing))
            }
            launch {
                delay((slam.milliseconds * HIT).toLong() + 140)
                // Only foil shines.
                if (foil != null) light.sweep()
            }
            progress.snapTo(0f)
            progress.animateTo(1f, tween(slam.milliseconds, easing = LinearEasing))
        }
    }

    /** The ring and the spades that fly off when the card hits. */
    internal fun DrawScope.drawBurst(spade: Path) {
        if (!hasBurst) return
        val passed = sinceHit
        val ring = EaseOut.transform((passed / 420f).coerceAtMost(1f))
        val grow = lerp(0.72f, 1.12f + 0.23f * kind.reach, ring)
        val ringSize = Size(size.width + 70.dp.toPx(), size.height + 58.dp.toPx()) * grow
        drawRoundRect(
            color = Cream,
            topLeft = Offset(center.x - ringSize.width / 2, center.y - ringSize.height / 2),
            size = ringSize,
            cornerRadius = CornerRadius(34.dp.toPx() * grow),
            alpha = 0.9f * (1 - ring),
            style = Stroke(7.dp.toPx() * grow),
        )
        spades.forEach { it.drawAt(passed, spade, this) }
    }
}

/** Where a card is in the middle of a slam. */
internal data class Pose(val down: Float, val scale: Float, val spin: Float, val lean: Float) {
    val showsBack: Boolean get() = cos(spin * PI / 180) < 0
}

/** The part of a slam at which the card hits the table. */
private const val HIT = 0.84f
private const val HIGHEST = 0.5f

/** Up with a spin, down fast, squashed a little by the hit, and at rest. */
internal fun poseAt(progress: Float, slam: Slam): Pose {
    val start = Pose(down = 0f, scale = 1f, spin = 0f, lean = 0f)
    val top = Pose(down = -46f, scale = 1.2f, spin = slam.spin * 0.42f, lean = -7f)
    val hit = Pose(down = 5f, scale = 0.945f, spin = slam.spin, lean = 0f)
    val rest = Pose(down = 0f, scale = 1f, spin = slam.spin, lean = 0f)
    return when {
        progress <= HIGHEST -> between(start, top, Rising.transform(progress / HIGHEST))
        progress <= HIT -> between(top, hit, Falling.transform((progress - HIGHEST) / (HIT - HIGHEST)))
        else -> between(hit, rest, EaseOut.transform((progress - HIT) / (1 - HIT)))
    }
}

private fun between(from: Pose, to: Pose, share: Float) = Pose(
    down = lerp(from.down, to.down, share),
    scale = lerp(from.scale, to.scale, share),
    spin = lerp(from.spin, to.spin, share),
    lean = lerp(from.lean, to.lean, share),
)

private fun lerp(from: Float, to: Float, share: Float) = from + (to - from) * share

private class FlyingSpade(index: Int, slam: Slam) {
    private val angle = index / slam.spades.toFloat() * 2 * PI.toFloat() + Random.nextFloat() * 0.4f - 0.2f
    private val distance = (190 + Random.nextFloat() * 70) * slam.reach
    private val width = 16 + Random.nextFloat() * 20
    private val turn = Random.nextFloat() * 400 - 200
    private val milliseconds = (620 + Random.nextFloat() * 200) * slam.reach
    private val color = listOf(Cream, Color(0xFFA9B7F3), Color(0xFFDB8CA2)).random()

    fun drawAt(passed: Float, spade: Path, scope: DrawScope) = with(scope) {
        val time = passed / milliseconds
        if (time >= 1f) return@with
        val share = Flying.transform(time)
        val across = center.x + (cos(angle) * lerp(95f, distance, share)).dp.toPx()
        val down = center.y + (sin(angle) * lerp(130f, max(distance, 170f), share)).dp.toPx()
        val zoom = width.dp.toPx() / 100 * lerp(0.4f, 1f, share)
        withTransform({
            translate(across, down)
            rotate(turn * share, Offset.Zero)
            scale(zoom, zoom, Offset.Zero)
            translate(-50f, -50f)
        }) {
            // They stay solid for most of the way, and are gone before they stop.
            drawPath(spade, color, alpha = ((1 - time) / 0.4f).coerceAtMost(1f))
        }
    }
}

/** Follows [foil], and slams when that's what the change calls for. */
@Composable
fun rememberSlamState(
    foil: FoilWord?,
    light: CardLight,
    chooseSlam: (FoilWord) -> Slam,
    beforeSlam: suspend () -> Unit,
): SlamState {
    val state = remember { SlamState(foil, light) }
    val newest by rememberUpdatedState(foil)
    LaunchedEffect(state) {
        // An undo waits until the slam it cuts short has really stopped. Otherwise that one could have the last word.
        snapshotFlow { newest }.collectLatest { state.changeTo(it, chooseSlam, beforeSlam) }
    }
    return state
}

/** Puts [front] where the slam has it, and the card's back when that's what's facing you. */
@Composable
fun SlammingCard(state: SlamState, size: DpSize, modifier: Modifier = Modifier, front: @Composable () -> Unit) {
    val spade = remember { spadePath() }
    Box(
        modifier.size(size).drawWithContent {
            drawContent()
            with(state) { drawBurst(spade) }
        },
        contentAlignment = Alignment.Center,
    ) {
        val showsBack = state.pose.showsBack
        Box(
            Modifier.graphicsLayer {
                val pose = state.pose
                translationY = pose.down.dp.toPx()
                scaleX = pose.scale
                scaleY = pose.scale
                rotationZ = pose.lean
                rotationY = pose.spin
                cameraDistance = farAway()
            },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.alpha(if (showsBack) 0f else 1f)) { front() }
            // Turned around once more, so the back isn't in mirror writing.
            if (showsBack) Box(Modifier.graphicsLayer { rotationY = 180f }) { BackOf(size) }
        }
    }
}

/** A card in a poster's shape has the same back, in the middle of a cream card. */
@Composable
private fun BackOf(size: DpSize) {
    val width = minOf(size.width, size.height * (CARD_WIDTH / CARD_HEIGHT))
    Box(Modifier.size(size).background(Lottery.colors.cardFace, RoundedCornerShape(14.7.dp)), contentAlignment = Alignment.Center) {
        CardBack(width)
    }
}

/** 1100 dp away, so a turning card doesn't look bent. Android counts this distance in steps of 72 pixels. */
internal fun Density.farAway() = 1100.dp.toPx() / 72

private const val BURST_MILLISECONDS = 830
private val SHAKING = keyframes {
    durationMillis = 200
    0f at 0
    1f at 67
    -0.5f at 133
    0f at 200
}
private val Cream = Color(0xFFFFFBF4)
private val Rising: Easing = CubicBezierEasing(0.2f, 0.7f, 0.3f, 1f)
private val Falling: Easing = CubicBezierEasing(0.6f, 0f, 0.9f, 0.5f)
private val Flying: Easing = CubicBezierEasing(0.1f, 0.7f, 0.3f, 1f)
