package io.github.itsayyy.eventlottery.finding

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.common.BitMatrix
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.organizing.CodeCard
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.organizing.ShownCode
import io.github.itsayyy.eventlottery.organizing.codeSquares
import io.github.itsayyy.eventlottery.parts.Notice
import kotlin.math.abs
import kotlinx.coroutines.launch

/** The QR code on the back of an organizer's own card, and how far the card has turned. */
internal class EventCode(
    val isPrivate: Boolean,
    /** What the back shows. A code that goes away is still there while the card turns to its front. */
    val squares: BitMatrix?,
    /** Why there's no code, for someone who asked to see it. */
    val missing: Saving.Reason?,
    val isMaking: Boolean,
    private val turn: State<Float>,
    val onTurnOver: () -> Unit,
    /** For the button further down the page. The card has to be in view, or nobody sees it turn. */
    val onShow: () -> Unit,
) {
    /** From the front at 0 to the code at 1. */
    val turned: Float get() = turn.value
    val showsCode: Boolean get() = squares != null && turned > 0.5f
}

private class Printed(var squares: BitMatrix? = null)

/** The card only turns over once there's a code to show. Null for everyone who doesn't run this event. */
@Composable
internal fun rememberEventCode(
    details: EventDetails,
    isOld: Boolean,
    scroll: ScrollState,
    inviteCode: @Composable () -> ShownCode,
): EventCode? {
    if (details.standing !is Standing.Organizer) return null
    val event = details.event
    var isWanted by rememberSaveable { mutableStateOf(false) }
    // A public event's code is always the same, and works without a connection.
    val shown = when {
        !event.inviteOnly -> ShownCode.Works(eventLink(event.id))
        isWanted -> inviteCode()
        else -> null
    }
    val link = (shown as? ShownCode.Works)?.link
    val squares = remember(link) { link?.let(::codeSquares) }
    val printed = remember(event.inviteOnly) { Printed() }
    if (squares != null) printed.squares = squares

    val missing = when {
        !isWanted || link != null -> null
        isOld -> Saving.Reason.NoConnection
        else -> (shown as? ShownCode.Missing)?.why
    }
    val scope = rememberCoroutineScope()
    return EventCode(
        isPrivate = event.inviteOnly,
        squares = printed.squares,
        missing = missing,
        isMaking = isWanted && link == null && missing == null,
        turn = animateFloatAsState(if (isWanted && link != null) 1f else 0f, tween(460, easing = TurningOver), label = "turn"),
        onTurnOver = { isWanted = !isWanted },
        onShow = {
            scope.launch {
                scroll.animateScrollTo(0)
                isWanted = true
            }
        },
    )
}

/** An organizer's own card. Tapping it turns it over to its QR code, and back. */
@Composable
internal fun CardWithCode(code: EventCode, eventName: String, height: Dp, modifier: Modifier, front: @Composable () -> Unit) {
    val moves = code.isMaking && remember { ValueAnimator.areAnimatorsEnabled() }
    Box(
        modifier
            .then(if (moves) Modifier.waiting() else Modifier)
            .height(height)
            .clickable(
                remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(R.string.ready_turn),
                role = Role.Button,
                onClick = code.onTurnOver,
            )
            .graphicsLayer {
                // It comes off the table while it turns, and is highest when it's on its edge.
                val lift = 1 - abs(1 - 2 * code.turned)
                translationY = -18.dp.toPx() * lift
                rotationY = 180 * code.turned
                cameraDistance = farAway()
            },
        contentAlignment = Alignment.Center,
    ) {
        val squares = code.squares
        if (squares != null && code.showsCode) {
            // Turned around once more, so the code isn't in mirror writing. A wide poster's card is still growing then.
            CodeCard(eventName, squares, CARD_UNIT, Modifier.wrapContentHeight(unbounded = true).graphicsLayer { rotationY = 180f })
        } else {
            front()
        }
    }
}

/** What the code on the card does, or why there isn't one. */
@Composable
internal fun CodeNotice(code: EventCode, onShare: () -> Unit) {
    val missing = code.missing
    val space = Modifier.padding(bottom = 22.dp)
    when {
        missing != null -> {
            val why = if (missing == Saving.Reason.NoConnection) R.string.run_code_offline else R.string.run_code_missing
            Notice(stringResource(why), space)
        }
        !code.showsCode -> Unit
        code.isPrivate -> Notice(stringResource(R.string.run_code_private_details), space)
        else -> Notice(stringResource(R.string.run_code_public_details), space, stringResource(R.string.ready_share), onShare)
    }
}

private val TurningOver = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
