package io.github.itsayyy.eventlottery.finding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** How tall the hand is at its full size, with room for the cards that lean. */
internal val HAND_HEIGHT = 356.dp

private val FULL_CARD = DpSize(CARD_UNIT * CARD_WIDTH, CARD_UNIT * CARD_HEIGHT)
private val BETWEEN_CARDS = 92.dp
private const val LEAN = 11f

/** How far a finger moves to get to the next card. */
private val SWIPE = 170.dp

/** Faster than this counts as a flick, which goes to the next card even over a short distance. */
private val FLICK = 400.dp

/** The cards at each end give a little when someone pulls past them. */
private const val GIVE = 0.35f

/** Cards further from the front than this are out of sight. */
private const val IN_SIGHT = 2.4f

/**
 * Cards held like a hand, with one in front. Swiping goes through them, and so does tapping one at the side.
 * Tapping the front one calls [onOpen].
 *
 * It fits itself into the height it gets. [slam] is what the front card is doing, because the ones next to it
 * jump when it comes down. [flownOff] is how far they are on their way out of sight, from 0 to 1.
 */
@Composable
internal fun Hand(
    ids: List<String>,
    front: Int,
    onFront: (Int) -> Unit,
    onOpen: (Int) -> Unit,
    slam: SlamState?,
    modifier: Modifier = Modifier,
    flownOff: () -> Float = { 0f },
    card: @Composable (index: Int, size: DpSize) -> Unit,
) = BoxWithConstraints(modifier) {
    val scale = (maxHeight / HAND_HEIGHT).coerceAtMost(1f)
    val position = remember { Animatable(front.toFloat()) }
    var pulledTo by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val newestFront by rememberUpdatedState(front)
    val swipe = with(LocalDensity.current) { (SWIPE * scale).toPx() }
    val flick = with(LocalDensity.current) { FLICK.toPx() }

    LaunchedEffect(front) { position.animateTo(front.toFloat(), Moving) }

    Box(
        Modifier.fillMaxSize().draggable(
            rememberDraggableState { pixels ->
                pulledTo = (pulledTo - pixels / swipe).coerceIn(-GIVE, ids.lastIndex + GIVE)
                scope.launch { position.snapTo(pulledTo) }
            },
            Orientation.Horizontal,
            onDragStarted = { pulledTo = position.value },
            onDragStopped = { speed ->
                val next = when {
                    speed < -flick -> newestFront + 1
                    speed > flick -> newestFront - 1
                    else -> pulledTo.roundToInt()
                }.coerceIn(0, ids.lastIndex)
                onFront(next)
                position.animateTo(next.toFloat(), Moving)
            },
        ),
        contentAlignment = Alignment.TopCenter,
    ) {
        ids.forEachIndexed { index, id ->
            val isInSight by remember(index) { derivedStateOf { abs(index - position.value) <= IN_SIGHT } }
            if (isInSight) {
                key(id) {
                    val isFront = index == front
                    Box(
                        Modifier
                            .heldAt(distance = { index - position.value }, scale, slam, flownOff)
                            .clickable(
                                remember { MutableInteractionSource() },
                                indication = null,
                                onClickLabel = stringResource(if (isFront) R.string.whats_on_open else R.string.whats_on_to_front),
                                role = Role.Button,
                            ) { if (isFront) onOpen(index) else onFront(index) },
                    ) {
                        card(index, FULL_CARD * scale)
                    }
                }
            }
        }
    }
}

/** Fans the cards out around a point below them, like fingers holding them. [distance] is 0 for the front one. */
private fun Modifier.heldAt(distance: () -> Float, scale: Float, slam: SlamState?, flownOff: () -> Float) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(placeable.width, placeable.height) {
        val away = distance()
        placeable.placeWithLayer(0, 0, zIndex = -abs(away)) {
            // Only the cards next to the one that lands jump, and it's always the front one.
            val jump = if (abs(away) < 0.5f || slam == null) 0f else jumpAt(slam.sinceHit)
            val side = if (away < 0) -1 else 1
            translationX = (BETWEEN_CARDS.toPx() * away + side * 15.dp.toPx() * jump.coerceAtLeast(0f)) * scale
            translationY = -25.dp.toPx() * jump * scale
            rotationZ = LEAN * away + side * 6f * jump.coerceAtLeast(0f)
            scaleX = 1 - 0.1f * abs(away).coerceAtMost(1f)
            scaleY = scaleX
            transformOrigin = TransformOrigin(0.5f, 1.3f)
            if (abs(away) >= 0.5f) {
                val share = flownOff()
                translationX = lerp(translationX, side * (230.dp + 92.dp * abs(away)).toPx(), share)
                rotationZ = lerp(rotationZ, 20 * away, share)
            }
        }
    }
}

/** How high the neighbours are, [milliseconds] after the front card hit the table: up, down, and one small bounce. */
internal fun jumpAt(milliseconds: Float): Float {
    val share = milliseconds / JUMP_MILLISECONDS
    return when {
        share >= 1f || share <= 0f -> 0f
        share < 0.375f -> EaseOut.transform(share / 0.375f)
        share < 0.75f -> 1 - EaseIn.transform((share - 0.375f) / 0.375f)
        share < 0.88f -> 0.2f * (share - 0.75f) / 0.13f
        else -> 0.2f * (1 - share) / 0.12f
    }
}

private const val JUMP_MILLISECONDS = 450f
private val Moving = tween<Float>(340, easing = Settling)

private operator fun DpSize.times(scale: Float) = DpSize(width * scale, height * scale)
