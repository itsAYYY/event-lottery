package io.github.itsayyy.eventlottery.card

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * The light on a joined card. It follows a finger or mouse, and fades when that leaves.
 *
 * [position] goes from 0 to 1 across the card and down it. [strength] is 0 when the light is off.
 */
@Stable
class CardLight(private val movementAllowed: Boolean = true) {
    var position by mutableStateOf(Offset(0.5f, 0.5f))
        private set
    var strength by mutableFloatStateOf(0f)
        private set

    /** How far the card leans towards the light, from 0 to 1. Zero for people who turned animations off. */
    val tilt: Float get() = if (movementAllowed) strength else 0f

    internal var moving by mutableStateOf(false)
        private set
    private var target = position
    private var touched = false
    private var sweepTime: Float? = null

    /** Shines the light at [position] until [leave] is called. */
    fun moveTo(position: Offset) {
        target = Offset(position.x.coerceIn(0f, 1f), position.y.coerceIn(0f, 1f))
        if (strength == 0f) this.position = target
        touched = true
        sweepTime = null
        moving = true
    }

    fun leave() {
        touched = false
    }

    /** Sends the light across the whole card once. Used right after joining, so phones show it too. */
    fun sweep() {
        if (touched || !movementAllowed) return
        sweepTime = 0f
        moving = true
    }

    /** Moves the light on by [milliseconds]. */
    internal fun step(milliseconds: Float) {
        val sweep = sweepTime
        if (sweep != null) stepSweep(sweep + milliseconds) else stepTowardsTarget(milliseconds)
    }

    private fun stepSweep(time: Float) {
        val progress = min(1f, time / SWEEP_MILLISECONDS)
        position = Offset(-0.1f + 1.2f * progress, 0.15f + 0.7f * progress)
        strength = sin(PI.toFloat() * progress)
        sweepTime = time
        if (progress == 1f) turnOff()
    }

    private fun stepTowardsTarget(milliseconds: Float) {
        // A long pause between frames counts as a short one, so the light never jumps.
        val share = 1 - exp(-min(LONGEST_FRAME, milliseconds) / FOLLOW_MILLISECONDS)
        position += (target - position) * share
        strength += ((if (touched) 1f else 0f) - strength) * share
        if (!touched && strength < 0.01f) turnOff()
    }

    private fun turnOff() {
        strength = 0f
        sweepTime = null
        moving = false
    }

    private companion object {
        const val SWEEP_MILLISECONDS = 900f
        const val FOLLOW_MILLISECONDS = 70f
        const val LONGEST_FRAME = 50f
    }
}

/** Remembers a light and keeps it moving. It does no work while the light is off. */
@Composable
fun rememberCardLight(): CardLight {
    val light = remember { CardLight(movementAllowed = ValueAnimator.areAnimatorsEnabled()) }
    LaunchedEffect(light, light.moving) {
        if (!light.moving) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (light.moving) {
            val now = withFrameNanos { it }
            light.step((now - last) / 1_000_000f)
            last = now
        }
    }
    return light
}

/** Points the light at the finger or mouse. It only watches, so swipes and taps still work. */
internal fun Modifier.followedBy(light: CardLight): Modifier = pointerInput(light) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pointer = event.changes.first()
            val hovering = pointer.type == PointerType.Mouse && event.type != PointerEventType.Exit
            if (pointer.pressed || hovering) {
                light.moveTo(Offset(pointer.position.x / size.width, pointer.position.y / size.height))
            } else {
                light.leave()
            }
        }
    }
}
