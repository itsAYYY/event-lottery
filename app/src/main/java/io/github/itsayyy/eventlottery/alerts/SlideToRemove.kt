package io.github.itsayyy.eventlottery.alerts

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val GAP = 12.dp

/** Around the word on the button. */
private val INSIDE = 22.dp

/** How much further than the button someone has to slide before letting go removes it. */
private val FURTHER = 88.dp

/**
 * Lets someone slide [content] to the left. A short slide leaves a Remove button to tap. A long one removes it
 * when they let go, and the button says so while they slide.
 *
 * Only one row at a time has its button out, so the list remembers which one. [isOpen] is whether it's this one.
 * Screen readers skip the button, so give the content an action of its own.
 */
@Composable
internal fun SlideToRemove(isOpen: Boolean, onOpenChange: (Boolean) -> Unit, onRemove: () -> Unit, content: @Composable () -> Unit) {
    val style = MaterialTheme.typography.labelLarge
    val remove = stringResource(R.string.alert_remove)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // The button is as wide as its word needs, so large text fits too.
    val openAt = with(density) {
        remember(remove, style, density) { measurer.measure(remove, style).size.width + (GAP + INSIDE * 2).toPx() }
    }
    val goneAt = openAt + with(density) { FURTHER.toPx() }

    val slide = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(0) }
    var isSliding by remember { mutableStateOf(false) }
    val isButtonOut by remember { derivedStateOf { slide.value < 0 } }
    val isFar by remember(goneAt) { derivedStateOf { isSliding && slide.value < -goneAt } }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(isFar) { if (isFar) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    // Also when another row opened.
    LaunchedEffect(isOpen) { if (!isOpen && !isSliding) slide.animateTo(0f, settle) }

    fun slideOut() = scope.launch {
        isSliding = false
        if (ValueAnimator.areAnimatorsEnabled()) slide.animateTo(-width.toFloat() * 1.1f, tween(165, easing = EaseIn))
        onRemove()
    }

    Box(
        Modifier
            .onSizeChanged { width = it.width }
            .draggable(
                state = rememberDraggableState { change -> scope.launch { slide.snapTo((slide.value + change).coerceIn(-width.toFloat(), 0f)) } },
                orientation = Orientation.Horizontal,
                onDragStarted = {
                    isSliding = true
                    onOpenChange(true)
                },
                onDragStopped = {
                    if (isFar) {
                        slideOut()
                    } else {
                        isSliding = false
                        val staysOpen = slide.value < -openAt / 2
                        if (!staysOpen) onOpenChange(false)
                        slide.animateTo(if (staysOpen) -openAt else 0f, settle)
                    }
                },
            ),
    ) {
        Box(Modifier.graphicsLayer { translationX = slide.value }) { content() }
        if (isButtonOut) Box(
            Modifier
                .matchParentSize()
                .clearAndSetSemantics {}
                .padding(vertical = GAP),
            contentAlignment = Alignment.CenterEnd,
        ) {
            val isTouchable = isOpen && !isSliding
            Box(
                Modifier
                    .fillMaxHeight()
                    .widthOf { max(0f, -slide.value - GAP.toPx()) }
                    .clip(Lottery.shapes.button)
                    .background(Lottery.colors.text)
                    .clickable(enabled = isTouchable) { slideOut() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (isFar) stringResource(R.string.alert_let_go) else remove,
                    // It comes in once there's room for it.
                    Modifier.padding(horizontal = 6.dp).graphicsLayer { alpha = ((-slide.value - openAt * 0.6f) / (openAt * 0.25f)).coerceIn(0f, 1f) },
                    color = Lottery.colors.page,
                    style = style,
                    textAlign = TextAlign.Center,
                    softWrap = isFar,
                )
            }
        }
    }
}

private val settle = tween<Float>(200, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f))

/** Reads the width while laying out, so sliding doesn't draw everything again. */
private fun Modifier.widthOf(width: Density.() -> Float) = layout { content, constraints ->
    val wide = width().roundToInt().coerceIn(0, constraints.maxWidth)
    val placed = content.measure(Constraints.fixed(wide, constraints.maxHeight))
    layout(wide, constraints.maxHeight) { placed.place(0, 0) }
}
