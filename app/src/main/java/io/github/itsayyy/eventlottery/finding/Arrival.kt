package io.github.itsayyy.eventlottery.finding

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.util.lerp
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.card.OpeningCard

/**
 * How an event's page comes in and leaves. When it was opened from a card in a list, that card grows into its place on
 * the page while the rest fades in around it, and shrinks back on the way out. Otherwise the whole page fades.
 *
 * [moved] and [faded] go from 0 to 1 on the way in. They're only read while drawing, because they change on every frame.
 */
@Stable
class Arrival(
    val opened: OpenedCard? = null,
    internal val isMoving: () -> Boolean = { false },
    private val moved: () -> Float = { 1f },
    private val faded: () -> Float = { 1f },
) {
    /** Where the card lies on the page once it's there. */
    internal var cardOnPage by mutableStateOf<Rect?>(null)

    /** For the paper and the blue table. */
    internal fun fade(): Float = faded()

    /** For the words and buttons. Around a growing card they wait until the list's own words are gone, and leave before those are back. */
    internal fun fadeOfWords(): Float = if (opened?.place == null) faded() else ((moved() - 0.35f) / 0.45f).coerceIn(0f, 1f)

    /** For what comes up from below: 1 when it still has all the way to go. */
    internal fun stillBelow(): Float = if (opened?.place == null) 0f else 1 - moved()

    /** The page's own card only shows once the growing one has landed on it. */
    internal fun strengthOfOwnCard(): Float = when {
        opened?.place == null -> faded()
        moved() < 1f -> 0f
        else -> 1f
    }

    /** From 0 for a card that looks like it does in the list, to 1 for one that looks like it does on the page. */
    internal fun openness(): Float = moved()

    /** Moves the card from the list, which is drawn as big as the page's. */
    internal fun GraphicsLayerScope.moveGrowingCard() {
        val share = moved()
        val from = opened?.place
        if (from == null || share >= 1f) {
            alpha = 0f
            return
        }
        // On the very first frame the page doesn't know yet where its card goes.
        val to = cardOnPage ?: from
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = lerp(from.width / CARD.width.toPx(), 1f, share)
        scaleY = scaleX
        translationX = lerp(from.center.x, to.center.x, share) - size.width * scaleX / 2
        translationY = lerp(from.center.y, to.center.y, share) - size.height * scaleY / 2
    }
}

private val CARD = DpSize(CARD_UNIT * CARD_WIDTH, CARD_UNIT * CARD_HEIGHT)
internal const val GROWING_CARD_TAG = "growing card"

/** [screen] is the page's own coming and going, from the navigation. It waits until everything here has arrived. */
@Composable
fun rememberArrival(eventId: String, screen: Transition<EnterExitState>): Arrival {
    val cards = LocalOpenableCards.current
    val opened = remember { cards.openedOf(eventId) }
    DisposableEffect(opened) {
        opened?.isAway = true
        onDispose { opened?.isAway = false }
    }
    val moved = screen.animateFloat({ tween(if (targetState == EnterExitState.Visible) 400 else 320, easing = Growing) }, label = "moved") {
        if (it == EnterExitState.Visible) 1f else 0f
    }
    val faded = screen.animateFloat(
        { tween(160, delayMillis = if (opened != null && targetState == EnterExitState.PostExit) 110 else 0, easing = LinearEasing) },
        label = "faded",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    return remember(opened, screen) {
        Arrival(opened, isMoving = { screen.currentState != screen.targetState }, { moved.value }, { faded.value })
    }
}

/** The page's card. It also tells [arrival] where the card has to go. */
internal fun Modifier.arriving(arrival: Arrival): Modifier = this
    .onGloballyPositioned { arrival.cardOnPage = it.wholeBoundsInRoot() }
    .graphicsLayer { alpha = arrival.strengthOfOwnCard() }

/**
 * The card on its way between the list and the page. It lies over everything, because a card from the bottom of a list
 * would otherwise slide out from under the page's buttons. A poster opens into its own shape on the way.
 */
@Composable
internal fun GrowingCard(arrival: Arrival) {
    val opened = arrival.opened
    if (opened == null || !arrival.isMoving()) return
    val modifier = Modifier
        .wrapContentSize(Alignment.TopStart, unbounded = true)
        .graphicsLayer { with(arrival) { moveGrowingCard() } }
        .clearAndSetSemantics { testTag = GROWING_CARD_TAG }
    val look = if (opened.details.standing == Standing.Removed) modifier.grey() else modifier
    val face = opened.face
    when {
        face == null -> CardBack(CARD.width, look)
        face.picture is CardPicture.Poster -> {
            val onPage = with(LocalDensity.current) { arrival.cardOnPage?.size?.toDpSize() }
            OpeningCard(face, CARD_UNIT, onPage ?: CARD, arrival.openness(), look)
        }
        else -> EventCard(face, CARD.width, look)
    }
}

internal val Growing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)
