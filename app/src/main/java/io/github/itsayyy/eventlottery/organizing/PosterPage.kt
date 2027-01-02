package io.github.itsayyy.eventlottery.organizing

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.card.LARGEST_ZOOM
import io.github.itsayyy.eventlottery.card.PICTURE_HEIGHT
import io.github.itsayyy.eventlottery.card.PICTURE_WIDTH
import io.github.itsayyy.eventlottery.card.rectFor
import io.github.itsayyy.eventlottery.finding.BackArrow
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.LineIcon
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.BottomMessageArea
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.PageSides
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Everything the poster page can ask for. */
class PosterTaps(
    val onBack: () -> Unit,
    val onChoose: () -> Unit,
    /** How far it moved in card units, and how many times bigger it got. */
    val onMove: (right: Float, down: Float, zoomBy: Float) -> Unit,
    val onZoom: (Float) -> Unit,
    val onCorners: (Boolean) -> Unit,
    val onUse: () -> Unit,
    val onChange: () -> Unit,
    val onRemove: () -> Unit,
    val onTryAgain: () -> Unit,
)

/**
 * The organizer places their poster on the card, which looks exactly like it will on the event. [card] is what the
 * event has without a poster. [onUsed] is called once the card has jumped into place.
 */
@Composable
fun PosterPage(state: PosterState, card: CardFace, taps: PosterTaps, onUsed: () -> Unit = {}) {
    val stage = state.stage
    val onCard = stage as? PosterStage.OnCard
    val isKept = onCard?.isKept == true
    val hasLargeText = LocalDensity.current.fontScale >= LARGE_TEXT
    Messages(state, isKept)

    Column(Modifier.fillMaxSize().background(Lottery.colors.page).statusBarsPadding()) {
        TitleBar(stringResource(if (isKept) R.string.poster_yours else R.string.poster_title), taps.onBack) {
            if (isKept) {
                TextButton(taps.onRemove, enabled = !state.isBusy, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text(stringResource(R.string.button_remove_it), color = Lottery.colors.blueText, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (onCard == null && stage != PosterStage.None) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = PageSides)) {
                NoCard(stage, taps)
            }
            return@Column
        }

        val face = if (onCard == null) card else card.copy(picture = onCard.poster.onCard(onCard.image))
        Desk(face, onCard, canMove = onCard != null && !isKept && !state.isBusy, state.timesUsed, onUsed, taps, Modifier.weight(1f))
        Box {
            // They keep their room once the poster is on the event, so the card doesn't change its size.
            if (onCard != null) Controls(onCard, hasLargeText, taps, Modifier.shownWhen(!isKept))
            if (onCard == null || isKept) Hint(if (isKept) R.string.poster_kept else R.string.poster_none, Modifier.padding(horizontal = PageSides))
            // Takes no room of its own, so the card stays where it is when a message comes up.
            Box(Modifier.matchParentSize().wrapContentHeight(Alignment.Bottom, unbounded = true)) { BottomMessageArea(isAboveFoot = true) }
        }
        Foot(state, onCard, hasLargeText, taps)
    }
}

/** The page itself has the page's own colour, so nothing takes the eye off the card. */
@Composable
private fun TitleBar(title: String, onBack: () -> Unit, end: @Composable () -> Unit) {
    val style = MaterialTheme.typography.headlineMedium
    // The same as on every other page: titles are big already, so they only grow a little with the phone's text size.
    val growth = LocalDensity.current.fontScale.let { minOf(it, 1.25f) / it }
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, start = PageSides - 10.dp, end = PageSides - 10.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(stringResource(R.string.back), onBack, Modifier.padding(end = 6.dp), BackArrow, ink = Lottery.colors.text)
        BasicText(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = style.copy(color = Lottery.colors.text),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = style.fontSize * growth, stepSize = 0.5.sp),
        )
        end()
    }
}

/** What just happened, at the bottom. The poster itself stays on the page. */
@Composable
private fun Messages(state: PosterState, isKept: Boolean) {
    val messages = LocalBottomMessages.current
    val text = when (state.whyNot) {
        null -> if (state.wasRemoved) R.string.poster_removed else null
        Saving.Reason.NoConnection -> if (isKept) R.string.poster_not_removed else R.string.poster_not_saved
        Saving.Reason.EventChanged -> R.string.poster_event_gone
        Saving.Reason.NoProfile, Saving.Reason.SomethingElse -> R.string.problem_else
    }?.let { stringResource(it) }
    LaunchedEffect(text) { if (text != null) messages.show(text) }
}

/** For when there's no card to show. */
@Composable
private fun NoCard(stage: PosterStage, taps: PosterTaps) = when (stage) {
    PosterStage.Opening -> NothingHere(stringResource(R.string.poster_opening), stringResource(R.string.poster_opening_details), isBusy = true)
    PosterStage.WontOpen -> NothingHere(
        title = stringResource(R.string.poster_wont_open),
        details = stringResource(R.string.poster_wont_open_details),
        button = stringResource(R.string.button_choose_another),
        onButton = taps.onChoose,
    )
    PosterStage.Gone -> NothingHere(
        title = stringResource(R.string.poster_gone),
        details = stringResource(R.string.poster_gone_details),
        button = stringResource(R.string.button_add_another),
        onButton = taps.onChoose,
    )
    is PosterStage.Unreachable -> NotHereYet(Live.Failed(stage.why), stringResource(R.string.the_poster), taps.onTryAgain)
    else -> NotHereYet(Live.Loading, stringResource(R.string.the_poster), taps.onTryAgain)
}

/** The card, with the rest of the poster showing faintly around it. Dragging and pinching work anywhere on it. */
@Composable
private fun Desk(
    face: CardFace,
    onCard: PosterStage.OnCard?,
    canMove: Boolean,
    timesUsed: Int,
    onUsed: () -> Unit,
    taps: PosterTaps,
    modifier: Modifier,
) {
    var isMoving by remember { mutableStateOf(false) }
    val corners by animateFloatAsState(if (isMoving) FADED_CORNERS else 1f, tween(150), label = "corners")
    val jump = remember { Animatable(0f) }
    var seen by rememberSaveable { mutableIntStateOf(timesUsed) }
    LaunchedEffect(timesUsed) {
        if (timesUsed == seen) return@LaunchedEffect
        seen = timesUsed
        if (ValueAnimator.areAnimatorsEnabled()) {
            jump.animateTo(1f, tween(JUMP_MILLISECONDS, easing = LinearEasing))
            jump.snapTo(0f)
            delay(LOOK_MILLISECONDS)
        }
        onUsed()
    }

    BoxWithConstraints(modifier.fillMaxWidth(), Alignment.Center) {
        val unit = minOf((maxWidth - 48.dp) / CARD_WIDTH, (maxHeight - 32.dp) / CARD_HEIGHT, BIGGEST_UNIT)
        val movable = if (canMove) Modifier.movable(with(LocalDensity.current) { unit.toPx() }, onMoving = { isMoving = it }, taps.onMove) else Modifier
        val around = if (canMove && onCard != null) Modifier.posterAround(onCard, unit) else Modifier
        Box(Modifier.fillMaxSize().then(movable).then(around), Alignment.Center) {
            EventCard(face, unit * CARD_WIDTH, Modifier.jumping { jump.value }, cornerStrength = { corners })
        }
    }
}

/** Dragging and pinching, and for screen readers an action for each direction. */
@Composable
private fun Modifier.movable(unit: Float, onMoving: (Boolean) -> Unit, onMove: (Float, Float, Float) -> Unit): Modifier {
    val description = stringResource(R.string.poster_on_card)
    val directions = listOf(
        stringResource(R.string.poster_move_left) to Offset(-1f, 0f),
        stringResource(R.string.poster_move_right) to Offset(1f, 0f),
        stringResource(R.string.poster_move_up) to Offset(0f, -1f),
        stringResource(R.string.poster_move_down) to Offset(0f, 1f),
    )
    return semantics {
        contentDescription = description
        customActions = directions.map { (name, way) ->
            CustomAccessibilityAction(name) {
                onMove(way.x, way.y, 1f)
                true
            }
        }
    }.pointerInput(unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            onMoving(true)
            do {
                val touch = awaitPointerEvent()
                val moved = touch.calculatePan()
                val zoomedBy = touch.calculateZoom()
                if (moved != Offset.Zero || zoomedBy != 1f) {
                    onMove(moved.x / unit, moved.y / unit, zoomedBy)
                    touch.changes.forEach { it.consume() }
                }
            } while (touch.changes.any { it.pressed })
            onMoving(false)
        }
    }
}

/** What falls outside of the card, so people see what they're cutting off. It stays clear of the slider and the title. */
private fun Modifier.posterAround(onCard: PosterStage.OnCard, unit: Dp) = drawBehind {
    val image = onCard.image
    val place = onCard.poster.placement.rectFor(image.width.toFloat(), image.height.toFloat(), onCard.poster.corners)
    val pictureLeft = (size.width - PICTURE_WIDTH * unit.toPx()) / 2
    val pictureTop = (size.height - PICTURE_HEIGHT * unit.toPx()) / 2
    clipRect {
        drawImage(
            image = image,
            dstOffset = IntOffset((pictureLeft + place.left * unit.toPx()).roundToInt(), (pictureTop + place.top * unit.toPx()).roundToInt()),
            dstSize = IntSize((place.width * unit.toPx()).roundToInt(), (place.height * unit.toPx()).roundToInt()),
            alpha = 0.26f,
            filterQuality = FilterQuality.Medium,
        )
    }
}

/** Up, a little too far down, and in its place. [progress] goes from 0 to 1. */
private fun Modifier.jumping(progress: () -> Float) = graphicsLayer {
    val now = progress()
    if (now == 0f || now == 1f) return@graphicsLayer
    val (up, landing) = 0.45f to 0.8f
    fun between(from: Float, to: Float, share: Float) = from + (to - from) * share
    val (height, scale, lean) = when {
        now < up -> EaseOut.transform(now / up).let { Triple(-14f * it, 1f + 0.05f * it, -2f * it) }
        now < landing -> EaseIn.transform((now - up) / (landing - up)).let { Triple(between(-14f, 2f, it), between(1.05f, 0.97f, it), between(-2f, 0f, it)) }
        else -> ((now - landing) / (1 - landing)).let { Triple(between(2f, 0f, it), between(0.97f, 1f, it), 0f) }
    }
    translationY = height.dp.toPx()
    scaleX = scale
    scaleY = scale
    rotationZ = lean
}

@Composable
private fun Controls(onCard: PosterStage.OnCard, hasLargeText: Boolean, taps: PosterTaps, modifier: Modifier) {
    val poster = onCard.poster
    val zoomText = stringResource(R.string.poster_zoom)
    Column(modifier.padding(horizontal = PageSides)) {
        Row(Modifier.heightIn(min = 48.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Text(zoomText, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge)
            Slider(
                value = poster.placement.zoom,
                onValueChange = taps.onZoom,
                modifier = Modifier.weight(1f).semantics { contentDescription = zoomText },
                enabled = !onCard.isKept,
                valueRange = onCard.smallestZoom..LARGEST_ZOOM,
                colors = SliderDefaults.colors(
                    thumbColor = Lottery.colors.blueButton,
                    activeTrackColor = Lottery.colors.blueButton,
                    inactiveTrackColor = Lottery.colors.line,
                ),
            )
        }
        // It only repeats what the card shows while someone moves it, so the card gets the room.
        if (!hasLargeText) Hint(if (poster.corners) R.string.poster_hint_corners else R.string.poster_hint)
        SwitchRow(stringResource(R.string.poster_corners), details = null, poster.corners, taps.onCorners)
    }
}

@Composable
private fun Hint(text: Int, modifier: Modifier = Modifier) = Text(
    stringResource(text),
    modifier.fillMaxWidth().padding(vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
    color = Lottery.colors.quietText,
    style = MaterialTheme.typography.bodyLarge,
    textAlign = TextAlign.Center,
)

/** Leaves the room it takes, but nobody can see it or tap it. */
private fun Modifier.shownWhen(isShown: Boolean) = if (isShown) this else alpha(0f).clearAndSetSemantics {}

@Composable
private fun Foot(state: PosterState, onCard: PosterStage.OnCard?, hasLargeText: Boolean, taps: PosterTaps) {
    val choose = stringResource(R.string.button_choose_picture)
    Box(Modifier.navigationBarsPadding().padding(start = PageSides, end = PageSides, top = 12.dp, bottom = 20.dp)) {
        if (onCard == null) {
            PageButton(choose, ButtonLook.Blue, taps.onChoose, Modifier.fillMaxWidth().heightIn(min = 56.dp))
            return@Box
        }
        val text = when {
            state.isBusy -> R.string.button_saving
            onCard.isKept -> R.string.button_change_it
            state.whyNot != null -> R.string.button_try_again
            else -> R.string.button_use_poster
        }
        val other = @Composable { modifier: Modifier ->
            PageButton(choose, ButtonLook.BlueOutline, taps.onChoose, modifier.heightIn(min = 56.dp), enabled = !state.isBusy)
        }
        val main = @Composable { modifier: Modifier ->
            val onClick = if (onCard.isKept) taps.onChange else taps.onUse
            PageButton(stringResource(text), ButtonLook.Blue, onClick, modifier.heightIn(min = 56.dp), enabled = !state.isBusy)
        }
        if (hasLargeText) {
            ButtonPair(other = { other(Modifier) }, main = { main(Modifier) })
        } else {
            // Always next to each other, also when the words need two lines. Under each other they would take room
            // from the card, and it would change its size when the words change.
            Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
                other(Modifier.weight(1f).fillMaxHeight())
                main(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
internal fun PosterQuestion.words(): Ask = when (this) {
    PosterQuestion.UseItFirst -> Ask(
        title = stringResource(R.string.poster_use_first),
        details = stringResource(R.string.poster_use_first_details),
        yes = stringResource(R.string.button_use_it),
        no = stringResource(R.string.button_leave_it_out),
        later = stringResource(R.string.save_first_stay),
    )
    PosterQuestion.Remove -> Ask(
        title = stringResource(R.string.poster_remove),
        details = stringResource(R.string.poster_remove_details),
        yes = stringResource(R.string.button_remove_it),
        no = stringResource(R.string.button_keep_it),
        look = ButtonLook.Dark,
    )
}

/** The hint under the slider goes from here on. */
private const val LARGE_TEXT = 1.5f

/** The biggest the card gets, on a phone with enough room. */
private val BIGGEST_UNIT = 12.dp
private const val FADED_CORNERS = 0.45f
private const val JUMP_MILLISECONDS = 420

/** How long the card stays in view before the page goes back to the form. */
private const val LOOK_MILLISECONDS = 200L
