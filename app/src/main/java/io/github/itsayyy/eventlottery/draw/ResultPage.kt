package io.github.itsayyy.eventlottery.draw

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.BackColor
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.card.spadePath
import io.github.itsayyy.eventlottery.finding.Action
import io.github.itsayyy.eventlottery.finding.Standing
import io.github.itsayyy.eventlottery.finding.farAway
import io.github.itsayyy.eventlottery.parts.faceOf
import io.github.itsayyy.eventlottery.theme.Lottery
import io.github.itsayyy.eventlottery.theme.ReadingFont
import io.github.itsayyy.eventlottery.theme.TitleFont
import kotlin.math.abs

/** What the result can ask for. The screen around it does the rest. */
class ResultTaps(
    /** The card starts to turn, so this is the moment they know. */
    val onTurnOver: () -> Unit,
    val onTap: (ResultTap) -> Unit,
)

/** Someone's result: a magic trick that leaves them one card, which they turn over themselves. */
@Composable
internal fun ResultPage(
    result: ResultDetails,
    action: Action,
    taps: ResultTaps,
    moves: Boolean = remember { ValueAnimator.areAnimatorsEnabled() },
) {
    val latest by rememberUpdatedState(result)
    val haptics = LocalHapticFeedback.current
    // Another draw brings another card, and then everything starts over.
    val reveal = remember(result.card.draw) {
        Reveal(result.card.size?.names, result.isTurned, moves, onFeel = { feel ->
            haptics.performHapticFeedback(if (feel == Reveal.Feel.Tick) HapticFeedbackType.SegmentTick else HapticFeedbackType.LongPress)
        })
    }
    LaunchedEffect(reveal) { reveal.keepMoving() }
    LaunchedEffect(reveal) { reveal.play(hasSpot = { latest.card.hasSpot }) }
    val isShown = reveal.phase == Reveal.Phase.Turning || reveal.phase == Reveal.Phase.Turned
    // Without animations the card is turned before anything is drawn, so waiting for it to be turning isn't enough.
    LaunchedEffect(reveal, isShown) { if (isShown && !latest.isTurned) taps.onTurnOver() }

    // Going back before deciding leads to the event's page, where the same buttons are.
    BackHandler(enabled = isShown) { taps.onTap(ResultTap.SeeEvent) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Lottery.colors.burgundyArea)) {
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        // Large text needs as much room under the card as a small phone has.
        val isTight = maxHeight < 700.dp || LocalDensity.current.fontScale >= LARGE_TEXT
        val stage = remember(maxWidth, maxHeight, statusBar, isTight) { Stage(maxWidth, maxHeight, statusBar, isTight) }
        if (isShown && !result.card.hasSpot) Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = reveal.behind }.background(Lottery.colors.page))
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val px = stage.scale * density
                translationX = reveal.jolt.x * px
                translationY = reveal.jolt.y * px
                rotationZ = reveal.jolt.y * 0.06f
                scaleX = 1 + 0.004f * abs(reveal.jolt.y)
                scaleY = scaleX
            },
        ) {
            OnStage(result, action, reveal, stage, isShown, taps.onTap)
        }
    }
}

/**
 * Where everything is. It's drawn for a phone of 412 by 915, and [scale] makes it fit a smaller one. All sizes in
 * here are in that phone's units. When it [isTight], the card and the big words leave more room for the sheet.
 */
internal class Stage(width: Dp, height: Dp, statusBar: Dp, isTight: Boolean) {
    val scale = minOf(1f, width / 412.dp, height / 640.dp)
    val height = height / scale
    val isSmall = isTight || this.height < 800.dp

    /** One card unit of the big card. */
    val unit = if (isSmall) 8.2f else 10.08f
    private val belowTheMiddle = this.height.value - if (isSmall) 732 else 915

    /** The middle of the card. */
    val middle = (if (isSmall) 392f else 484f) + belowTheMiddle * 0.45f
    private val extraTop = (statusBar / scale - 26.dp).coerceAtLeast(0.dp).value
    val openingTop = (if (isSmall) 34 else 64) + extraTop
    val resultTop = (if (isSmall) 38 else 76) + extraTop
    val cardWidth: Dp get() = (CARD_WIDTH * unit * scale).dp

    fun dp(units: Float): Dp = (units * scale).dp

    /**
     * Where the card comes to rest: between the big words, which end at [wordsEnd], and the sheet, which starts at
     * [sheetStart]. At most [largest] times its size, and smaller when there's less room.
     */
    fun rest(wordsEnd: Float, sheetStart: Float, largest: Float): CardPose {
        val room = sheetStart - wordsEnd
        val scale = ((room - 14) / (35 * unit)).coerceIn(SMALLEST_CARD, largest)
        return CardPose(y = wordsEnd + room / 2 - middle + if (isSmall) 6 else 0, scale = scale)
    }

    /** The sheet stops here, so there's always some room left for the card. */
    fun highestSheet(wordsEnd: Float): Float = height.value - wordsEnd - 35 * unit * SMALLEST_CARD - 20
}

private const val SMALLEST_CARD = 0.38f

@Composable
private fun BoxScope.OnStage(result: ResultDetails, action: Action, reveal: Reveal, stage: Stage, isShown: Boolean, onTap: (ResultTap) -> Unit) {
    val hasSpot = result.card.hasSpot
    val density = LocalDensity.current
    var wordsHeight by remember { mutableIntStateOf(0) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    val px = stage.scale * density.density
    val wordsEnd = stage.resultTop + wordsHeight / px
    val rest = stage.rest(wordsEnd, sheetStart = stage.height.value - sheetHeight / px, largest = if (hasSpot) 0.86f else 0.92f)

    val onStage = Modifier.align(Alignment.TopCenter)
    Light(reveal, stage, isShown && hasSpot)
    TrickAndBlasts(reveal, stage)
    if (isShown && hasSpot) CardsBehindTheAce(result, reveal, stage, rest, onStage)
    if (isShown && !hasSpot) NextCard(reveal, stage, rest, stillIn = result.standing !is Standing.NotIn, onStage)
    TheirCard(result, reveal, stage, rest, onStage)
    if (isShown) BigWords(hasSpot, reveal, stage, stillIn = result.standing !is Standing.NotIn, onStage.onSizeChanged { wordsHeight = it.height })
    if (!isShown) {
        OpeningWords(result, reveal, stage, onStage)
        PromptWords(reveal, stage, onStage)
    }
    Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = reveal.flash }.background(Cream))
    if (isShown) {
        ResultSheet(
            result,
            action,
            onTap,
            Modifier
                .align(Alignment.BottomCenter)
                .heightIn(max = stage.dp(stage.highestSheet(wordsEnd)))
                .onSizeChanged { sheetHeight = it.height }
                .graphicsLayer { translationY = size.height * 1.1f * (1 - reveal.sheet) },
        )
    }
    FlyingSpades(reveal, stage)
    if (reveal.phase == Reveal.Phase.Trick) {
        // Anywhere on the screen. Nobody has to sit through it twice.
        val skip = stringResource(R.string.result_skip)
        Spacer(
            Modifier
                .fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = reveal::skip)
                .semantics { contentDescription = skip },
        )
    }
}

/** The words on the stage are part of the picture, so they don't grow with the phone's text. */
@Composable
private fun stageText(stage: Stage, size: Float, color: Color, font: FontFamily = TitleFont, line: Float = 1.12f): TextStyle = with(LocalDensity.current) {
    TextStyle(
        color,
        stage.dp(size).toSp(),
        fontFamily = font,
        lineHeight = stage.dp(size * line).toSp(),
        textAlign = TextAlign.Center,
        // Otherwise a single line is as tall as the font would like it to be.
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}

/** "52 names. 14 spots." while the cards fly, and "Here's your card." after the blast. */
@Composable
private fun OpeningWords(result: ResultDetails, reveal: Reveal, stage: Stage, modifier: Modifier) {
    Column(modifier.padding(top = stage.dp(stage.openingTop), start = 24.dp, end = 24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(result.event.name, style = stageText(stage, 18f, Cream, ReadingFont, line = 1.44f), fontWeight = FontWeight.Bold)
        val isReady = reveal.phase == Reveal.Phase.Ready
        val words = if (isReady) stringResource(R.string.result_your_card) else openingWords(result.card.size)
        val arrival = remember(isReady) { Animatable(0f) }
        LaunchedEffect(isReady) { arrival.animateTo(1f, tween(220)) }
        Text(
            words,
            Modifier
                .padding(top = stage.dp(6f))
                .semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                }
                .graphicsLayer {
                    // Reading the frame draws this again once the blast takes the words away.
                    val isGone = reveal.frame >= 0 && !isReady && reveal.trick.hasBlown
                    alpha = if (isGone) 0f else arrival.value
                    scaleX = 1.25f - 0.25f * arrival.value
                    scaleY = scaleX
                },
            style = stageText(stage, if (stage.isSmall) 43f else 50f, Cream),
        )
    }
}

@Composable
private fun PromptWords(reveal: Reveal, stage: Stage, modifier: Modifier) {
    if (reveal.phase != Reveal.Phase.Ready) return
    val arrival = remember { Animatable(0f) }
    LaunchedEffect(Unit) { arrival.animateTo(1f, tween(260)) }
    val nudge = remember { Animatable(1f) }
    LaunchedEffect(reveal.shortTaps) {
        if (reveal.shortTaps > 0) nudge.animateTo(1f, keyframes { durationMillis = 320; 1.18f at 160 })
    }
    Text(
        stringResource(
            when {
                !reveal.moves -> R.string.result_tap
                reveal.prompt == Reveal.Prompt.Hold -> R.string.result_hold
                reveal.prompt == Reveal.Prompt.KeepHolding -> R.string.result_holding
                else -> R.string.result_still_holding
            },
        ),
        modifier.padding(top = stage.dp(stage.middle + 17.5f * stage.unit + 46)).graphicsLayer {
            alpha = arrival.value
            translationY = 10.dp.toPx() * (1 - arrival.value)
            scaleX = nudge.value
            scaleY = nudge.value
        },
        style = stageText(stage, 30f, Cream),
    )
}

/** What darkens around the card, what shines behind it, and the rays behind an ace. */
@Composable
private fun Light(reveal: Reveal, stage: Stage, hasRays: Boolean) = Canvas(Modifier.fillMaxSize()) {
    val px = stage.scale * density
    val middle = Offset(size.width / 2, stage.middle * px)
    if (reveal.showsTrick) drawRect(Color(0xFF1C020C), alpha = reveal.darkness)
    if (reveal.dim > 0) {
        drawRect(Brush.radialGradient(0f to Color(0x00280410), 0.26f to Color(0x00280410), 1f to Color(0xD9280410), center = middle, radius = 460 * px), alpha = reveal.dim)
    }
    if (reveal.glow > 0) {
        drawCircle(
            Brush.radialGradient(0f to Color(0xF2FFECE2), 0.45f to Color(0x8CFFBECD), 1f to Color(0x00FFBECD), center = middle, radius = 300 * px),
            radius = 300 * px,
            center = middle,
            alpha = reveal.glow,
        )
    }
    if (hasRays && reveal.showsRays) {
        val reach = 500 * px
        val centre = Offset(middle.x, middle.y - 46 * px)
        val light = Brush.radialGradient(0f to Color(0x21FFFBF4), 0.3f to Color(0x21FFFBF4), 1f to Color(0x00FFFBF4), center = centre, radius = reach)
        repeat(20) { ray ->
            drawArc(light, ray * 18f + 10 + 50 * reveal.rays, 9f, useCenter = true, Offset(centre.x - reach, centre.y - reach), Size(2 * reach, 2 * reach))
        }
    }
}

/** The trick, and the blasts behind the ace. */
@Composable
private fun TrickAndBlasts(reveal: Reveal, stage: Stage) {
    val density = LocalDensity.current
    val back = rememberBackPicture(sharpness = 1.8f * stage.scale * density.density)
    val pictures = remember(back, density) { TrickPictures(back, flamePictures(density)) }
    // The flames add light to each other, but not to the page behind them, so they need a layer of their own.
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        onStage(reveal, stage) {
            if (reveal.showsTrick) with(reveal.trick) { draw(pictures, reveal.blast, squeeze = if (stage.isSmall) 0.74f else 1f) }
            reveal.sinceWin?.let { age ->
                with(reveal.blast) {
                    draw(age, BlastColor.Royal)
                    draw(age - SECOND_BLAST, BlastColor.Rose)
                }
            }
        }
    }
}

@Composable
private fun FlyingSpades(reveal: Reveal, stage: Stage) {
    val spade = remember { spadePath() }
    Canvas(Modifier.fillMaxSize()) { onStage(reveal, stage) { with(reveal.thrown) { draw(spade) } } }
}

/** Draws in the stage's units, from the middle of the card. */
private fun DrawScope.onStage(reveal: Reveal, stage: Stage, draw: DrawScope.() -> Unit) {
    // What moves in the reveal isn't something Compose can see. Reading the frame is what draws this again.
    if (reveal.frame < 0) return
    val px = stage.scale * density
    withTransform({
        translate(size.width / 2, stage.middle * px)
        scale(px, px, Offset.Zero)
    }) { draw() }
}

/** Puts something the size of the card at [pose], which is measured from the middle of the screen. */
private fun Modifier.at(stage: Stage, pose: () -> CardPose): Modifier = this
    .offset(y = stage.dp(stage.middle - CARD_HEIGHT / 2 * stage.unit))
    .graphicsLayer {
        val now = pose()
        translationX = now.x * stage.scale * density
        translationY = now.y * stage.scale * density
        scaleX = now.scale
        scaleY = now.scale
        rotationZ = now.tilt
    }

@Composable
private fun TheirCard(result: ResultDetails, reveal: Reveal, stage: Stage, rest: CardPose, modifier: Modifier) {
    // It comes out of the blast, so until then there's nothing to see or touch.
    if (reveal.phase == Reveal.Phase.Trick && !reveal.isCardOut) return
    val hasSpot = result.card.hasSpot
    val place = if (hasSpot) rest.copy(x = 52 * rest.scale / 0.86f, tilt = 6f) else rest.copy(x = -20 * rest.scale / 0.92f, tilt = -4f)
    val isReady = reveal.phase == Reveal.Phase.Ready
    val breath = if (isReady && reveal.moves) breathing() else null
    Box(
        modifier
            .at(stage) {
                val now = reveal.pose.towards(place, reveal.settled)
                if (breath == null) now else now.copy(y = now.y - 7 * breath.value, tilt = now.tilt - 0.8f * breath.value)
            }
            .then(if (isReady) Modifier.turnsOver(reveal, stringResource(R.string.result_turn)) else Modifier)
            .size(stage.cardWidth, stage.cardWidth * (CARD_HEIGHT / CARD_WIDTH))
            .graphicsLayer {
                rotationY = reveal.turn
                cameraDistance = farAway()
            },
    ) {
        // Only there once the back has turned away, so a screen reader can't find the result before that.
        val showsFront = reveal.phase == Reveal.Phase.Turned || reveal.turn % 360 in 90f..270f
        if (showsFront) {
            Box(Modifier.graphicsLayer { rotationY = if (reveal.turn == 0f) 0f else 180f }) {
                ResultCard(hasSpot, result.event.name, stage.cardWidth)
                if (hasSpot && result.standing == Standing.Going) Stamp(stage)
            }
        } else {
            CardBack(stage.cardWidth)
        }
    }
}

@Composable
private fun breathing() = rememberInfiniteTransition(label = "breathing").animateFloat(
    0f,
    1f,
    infiniteRepeatable(tween(1_100, easing = EaseInOut), RepeatMode.Reverse),
    label = "breath",
)

/** Press and hold. A screen reader and a keyboard turn the card right away, and so does a tap without animations. */
private fun Modifier.turnsOver(reveal: Reveal, label: String): Modifier =
    if (!reveal.moves) {
        clickable(onClickLabel = label, role = Role.Button, onClick = reveal::turnOver).semantics { contentDescription = label }
    } else {
        pointerInput(reveal) {
            awaitEachGesture {
                awaitFirstDown().consume()
                reveal.grip()
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                reveal.letGo()
            }
        }.semantics {
            contentDescription = label
            role = Role.Button
            onClick(label) {
                reveal.turnOver()
                true
            }
        }
    }

/** "You're going", hit onto the ace like a rubber stamp. */
@Composable
private fun BoxScope.Stamp(stage: Stage) {
    val burgundy = Color(0xFF7B1E3A)
    val landing = remember { Animatable(0f) }
    LaunchedEffect(Unit) { landing.animateTo(1f, tween(170)) }
    val corner = RoundedCornerShape(stage.dp(9f))
    Text(
        stringResource(R.string.result_stamp),
        Modifier
            .align(Alignment.BottomStart)
            .offset(x = stage.dp(-20f), y = stage.dp(10f))
            .graphicsLayer {
                alpha = landing.value
                scaleX = 1.9f - 0.9f * landing.value
                scaleY = scaleX
                rotationZ = 14 - 21 * landing.value
            }
            .background(Lottery.colors.cardFace, corner)
            .border(stage.dp(4f), burgundy, corner)
            .padding(horizontal = stage.dp(18f), vertical = stage.dp(8f)),
        style = stageText(stage, 34f, burgundy, line = 1.2f),
        maxLines = 1,
        softWrap = false,
    )
}

/** The event's own card, and one with a deep burgundy back. They slide out as the ace settles. */
@Composable
private fun CardsBehindTheAce(result: ResultDetails, reveal: Reveal, stage: Stage, rest: CardPose, modifier: Modifier) {
    val face = faceOf(result.event, result.poster, FoilWord.InDraw, stage.cardWidth)
    val place = rest.copy(x = 52 * rest.scale / 0.86f, tilt = 6f)
    Box(modifier.at(stage) { CardPose().towards(place, reveal.behind) }.graphicsLayer { alpha = reveal.behind }) {
        Box(Modifier.graphicsLayer {
            translationX = -78 * stage.scale * density
            translationY = 16 * stage.scale * density
            rotationZ = -17f
        }) { EventCard(face, stage.cardWidth) }
        Box(Modifier.graphicsLayer {
            translationX = -26 * stage.scale * density
            translationY = 4 * stage.scale * density
            rotationZ = -7f
        }) { CardBack(stage.cardWidth, color = BackColor.Burgundy) }
    }
}

/** Another round could come, so a face-down card slides out from behind theirs. It goes away when they leave the draw. */
@Composable
private fun NextCard(reveal: Reveal, stage: Stage, rest: CardPose, stillIn: Boolean, modifier: Modifier) {
    val leaving = remember { Animatable(if (stillIn) 1f else 0f) }
    LaunchedEffect(stillIn) { leaving.animateTo(if (stillIn) 1f else 0f, tween(380)) }
    val hidden = rest.copy(scale = rest.scale * 0.98f)
    val peeking = rest.copy(x = 46 * rest.scale / 0.92f, y = rest.y - 4, tilt = 11f)
    Box(
        modifier
            .at(stage) { hidden.towards(peeking, reveal.nextCard * leaving.value) }
            .graphicsLayer { alpha = if (reveal.nextCard == 0f) 0f else leaving.value },
    ) { CardBack(stage.cardWidth) }
}

@Composable
private fun BigWords(hasSpot: Boolean, reveal: Reveal, stage: Stage, stillIn: Boolean, modifier: Modifier) {
    val place = modifier
        .padding(start = 24.dp, end = 24.dp)
        .fillMaxWidth()
        .offset(y = stage.dp(stage.resultTop))
        .semantics(mergeDescendants = true) {
            heading()
            liveRegion = LiveRegionMode.Assertive
        }
    if (hasSpot) {
        val style = stageText(stage, if (stage.isSmall) 54f else 86f, Cream, line = 1.06f)
        val first = @Composable { StampedLine(stringResource(R.string.result_won_first), style, stage) { reveal.firstLine } }
        val second = @Composable { StampedLine(stringResource(R.string.result_won_second), style, stage) { reveal.secondLine } }
        if (stage.isSmall) {
            Row(place, Arrangement.spacedBy(stage.dp(12f))) {
                first()
                second()
            }
        } else {
            Column(place) {
                first()
                second()
            }
        }
    } else {
        Column(place) {
            Text(
                stringResource(R.string.result_lost),
                Modifier.graphicsLayer { alpha = reveal.firstLine },
                style = stageText(stage, if (stage.isSmall) 50f else 60f, Lottery.colors.text),
            )
            val staying = remember { Animatable(if (stillIn) 1f else 0f) }
            LaunchedEffect(stillIn) { staying.animateTo(if (stillIn) 1f else 0f, tween(200)) }
            Text(
                stringResource(R.string.result_lost_second),
                Modifier.padding(top = stage.dp(2f)).graphicsLayer {
                    alpha = reveal.secondLine * staying.value
                    translationY = 8.dp.toPx() * (1 - reveal.secondLine)
                },
                style = stageText(stage, if (stage.isSmall) 26f else 30f, Lottery.colors.blueText, line = 1.26f),
            )
        }
    }
}

/** Comes down big and lands a little too small, like a stamp. */
@Composable
private fun StampedLine(text: String, style: TextStyle, stage: Stage, share: () -> Float) {
    // The font leaves a lot of room above and below its letters, which would push the two lines apart.
    val height = stage.dp(if (stage.isSmall) 57f else 92f)
    Box(
        Modifier.layout { line, constraints ->
            val placed = line.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            layout(placed.width, height.roundToPx()) { placed.place(0, (height.roundToPx() - placed.height) / 2) }
        },
    ) {
        Text(
            text,
            Modifier.graphicsLayer {
                val now = share()
                alpha = (now / 0.7f).coerceAtMost(1f)
                scaleX = if (now < 0.7f) 2.4f - 1.45f * (now / 0.7f) else 0.95f + 0.05f * (now - 0.7f) / 0.3f
                scaleY = scaleX
            },
            style = style,
        )
    }
}

private val Cream = Color(0xFFFFFBF4)
