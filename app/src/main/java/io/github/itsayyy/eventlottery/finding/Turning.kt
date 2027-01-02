package io.github.itsayyy.eventlottery.finding

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lifts the card a little and puts it down again, for as long as it takes. */
@Composable
internal fun Modifier.waiting(delayMilliseconds: Int = 0): Modifier {
    val lift by rememberInfiniteTransition(label = "waiting").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750, easing = EaseInOut), RepeatMode.Reverse, StartOffset(delayMilliseconds)),
        label = "lift",
    )
    return graphicsLayer {
        translationY = -7.dp.toPx() * lift
        rotationZ = -1.2f * lift
    }
}

/** The card that lay face down while the event was loading, turning over once it's here. */
@Stable
internal class Turning(isReady: Boolean, private var hasWaited: Boolean) {
    var showsFront by mutableStateOf(isReady && !hasWaited)
        private set
    private val turn = Animatable(0f)
    private val arrival = Animatable(if (hasWaited) 0f else 1f)

    /** How far around the card is, in degrees. 90 is on its edge. */
    val degrees: Float get() = turn.value

    /** From 0 to 1, for everything that comes in under the card. */
    val arrived: Float get() = arrival.value

    suspend fun follow(isReady: Boolean) {
        if (!isReady) {
            showsFront = false
            // Most events are here at once. Turning the card over for those would only slow people down.
            delay(200)
            hasWaited = true
        } else if (hasWaited && ValueAnimator.areAnimatorsEnabled()) {
            hasWaited = false
            turn.animateTo(90f, tween(170, easing = EaseIn))
            arrival.snapTo(0f)
            showsFront = true
            turn.snapTo(-90f)
            coroutineScope {
                launch { arrival.animateTo(1f, tween(280, easing = Settling)) }
                turn.animateTo(0f, tween(240, easing = Settling))
            }
        } else {
            // Also when an earlier turn was cut short.
            turn.snapTo(0f)
            arrival.snapTo(1f)
            showsFront = true
        }
    }
}

/**
 * Pass true for [hasWaited] when someone has been looking at a face-down card before this one, so it turns over
 * even if it's ready right away.
 */
@Composable
internal fun rememberTurning(isReady: Boolean, hasWaited: Boolean = false): Turning {
    val turning = remember { Turning(isReady, hasWaited) }
    LaunchedEffect(isReady) { turning.follow(isReady) }
    return turning
}

internal fun Modifier.turnedBy(turning: Turning) = graphicsLayer {
    rotationY = turning.degrees
    translationY = -20.dp.toPx() * abs(turning.degrees) / 90
    cameraDistance = farAway()
}

internal val Settling = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
