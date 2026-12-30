package io.github.itsayyy.eventlottery.organizing

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.common.BitMatrix
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.card.rememberCardLight
import io.github.itsayyy.eventlottery.finding.BackArrow
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.LineIcon
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Slam
import io.github.itsayyy.eventlottery.finding.SlamState
import io.github.itsayyy.eventlottery.finding.SlammingCard
import io.github.itsayyy.eventlottery.finding.Table
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.farAway
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

class EventReadyTaps(val onBack: () -> Unit, val onShare: () -> Unit, val onSeeEvent: () -> Unit)

/** Longer names than this get smaller letters, so the rest of the page still shows. */
private const val LONG_NAME = 24

/** One card unit, the same as on the event's own page, where the card goes next. */
private val BIG_UNIT = 9.2.dp
private val BIG_CARD_TOP = TOP_BAR + 20.dp
private val BIG_TABLE = BIG_CARD_TOP + BIG_UNIT * CARD_HEIGHT - 44.dp

/**
 * The event is out. Its card grows, slams down and turns over, and the back is its QR code. A private event's
 * code can come a little later or go away without a connection, so its card waits face up. It can't be shared,
 * because it soon stops working. [opensAt] is null when people can already join.
 */
@Composable
fun EventReadyPage(face: CardFace, code: ShownCode, isPrivate: Boolean, opensAt: Instant?, taps: EventReadyTaps) {
    val squares = remember(code) { (code as? ShownCode.Works)?.let { codeSquares(it.link) } }
    val hasCode = squares != null
    // Turning the phone doesn't play it all again.
    var hasPlayed by rememberSaveable { mutableStateOf(false) }
    val light = rememberCardLight()
    val slam = remember { SlamState(face.foil, light) }
    val moment = remember { ReadyMoment(slam, hasCode, isOver = hasPlayed || !ValueAnimator.areAnimatorsEnabled()) }
    LaunchedEffect(Unit) {
        moment.play()
        hasPlayed = true
    }
    LaunchedEffect(hasCode) { moment.codeIsThere(hasCode) }

    val scroll = rememberScrollState()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(Modifier.fillMaxSize().background(Lottery.colors.page)) {
        Box(Modifier.weight(1f)) {
            Box(Modifier.fillMaxSize().verticalScroll(scroll).graphicsLayer { translationY = slam.shake.toPx() }) {
                Table(height = statusBar + SMALL_TABLE + (BIG_TABLE - SMALL_TABLE) * moment.grown)
                Column(Modifier.fillMaxWidth().padding(top = statusBar + BIG_CARD_TOP), horizontalAlignment = Alignment.CenterHorizontally) {
                    TurningCard(face, squares, moment, slam)
                    Words(face.name, wordsAbout(code, isPrivate), opensAt, Modifier.arriving(moment))
                }
            }
            // Blue once the page scrolls under it, so the arrow is never white on beige.
            Box(Modifier.fillMaxWidth().background(if (scroll.value > 0) Lottery.colors.blueArea else Color.Transparent)) {
                LineIcon(stringResource(R.string.back), taps.onBack, Modifier.statusBarsPadding().padding(start = 10.dp), BackArrow)
            }
        }
        FootArea(Modifier.graphicsLayer { translationY = size.height * (1 - moment.arrived) }) {
            val seeEvent = @Composable { PageButton(stringResource(R.string.ready_see), ButtonLook.Blue, taps.onSeeEvent, Modifier.fillMaxWidth()) }
            if (isPrivate) {
                seeEvent()
            } else {
                ButtonPair(
                    other = { PageButton(stringResource(R.string.ready_share), ButtonLook.BlueOutline, taps.onShare) },
                    main = seeEvent,
                )
            }
        }
    }
}

@Composable
private fun TurningCard(face: CardFace, code: BitMatrix?, moment: ReadyMoment, slam: SlamState) {
    val scope = rememberCoroutineScope()
    // A code that goes away is still on the back while the card turns to its front.
    var printed by remember { mutableStateOf(code) }
    LaunchedEffect(code) { if (code != null) printed = code }
    val turns = if (code == null) {
        Modifier
    } else {
        Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = stringResource(R.string.ready_turn)) {
            scope.launch { moment.turnOver() }
        }
    }
    Box(
        turns.graphicsLayer {
            // It starts exactly where the small card was.
            val small = SMALL_UNIT / BIG_UNIT
            val zoom = (small + (1 - small) * moment.grown) * (1 + 0.05f * moment.lift)
            transformOrigin = TransformOrigin(0.5f, if (moment.grown < 1f) 0f else 0.5f)
            translationY = -16.dp.toPx() * (1 - moment.grown) - 18.dp.toPx() * moment.lift
            scaleX = zoom
            scaleY = zoom
            rotationY = moment.degrees
            cameraDistance = farAway()
        },
    ) {
        val onTheBack = code ?: printed
        if (onTheBack != null && moment.showsCode) {
            // Turned around once more, so the code isn't in mirror writing.
            CodeCard(face.name, onTheBack, BIG_UNIT, Modifier.graphicsLayer { rotationY = 180f })
        } else {
            val size = DpSize(BIG_UNIT * CARD_WIDTH, BIG_UNIT * CARD_HEIGHT)
            SlammingCard(slam, size) { EventCard(face, size.width) }
        }
    }
}

@Composable
private fun wordsAbout(code: ShownCode, isPrivate: Boolean): String = stringResource(
    when {
        !isPrivate -> R.string.ready_public
        code !is ShownCode.Missing -> R.string.ready_private
        code.why == Saving.Reason.NoConnection -> R.string.ready_private_offline
        else -> R.string.ready_private_no_code
    },
)

@Composable
private fun Words(name: String, where: String, opensAt: Instant?, modifier: Modifier) {
    Column(
        modifier.padding(horizontal = SIDES, vertical = 22.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.ready_title, name),
            Modifier.semantics { heading() },
            // Here and below: keeps the lines about as long as each other, so no word ends up alone.
            style = if (name.length > LONG_NAME) {
                MaterialTheme.typography.headlineMedium.copy(lineBreak = LineBreak.Heading)
            } else {
                MaterialTheme.typography.displaySmall.copy(lineBreak = LineBreak.Heading, lineHeight = 42.sp)
            },
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        val later = opensAt?.let { " " + stringResource(R.string.ready_opens, it.dayText()) }.orEmpty()
        Text(
            where + later,
            Modifier.widthIn(max = 320.dp),
            color = Lottery.colors.quietText,
            style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
            textAlign = TextAlign.Center,
        )
    }
}

private fun Modifier.arriving(moment: ReadyMoment) = graphicsLayer {
    alpha = moment.arrived
    translationY = 20.dp.toPx() * (1 - moment.arrived)
}

/** The steps from "Create event" to seeing the code, one after the other. */
@Stable
internal class ReadyMoment(private val slam: SlamState, private var hasCode: Boolean, isOver: Boolean) {
    private var hasLanded = isOver
    private val growth = Animatable(if (isOver) 1f else 0f)
    private val turn = Animatable(if (isOver && hasCode) 180f else 0f)
    private val arrival = Animatable(if (isOver) 1f else 0f)

    /** From the small card in the form, at 0, to the big one, at 1. */
    val grown: Float get() = growth.value

    /** From 0 to 1, for the words and buttons that come in last. */
    val arrived: Float get() = arrival.value

    val degrees: Float get() = turn.value
    val showsCode: Boolean get() = cos(degrees * PI / 180) < 0

    /** The card comes off the table while it turns, and is highest when it's on its edge. */
    val lift: Float get() = 1 - abs(1 - (degrees % 180) / 90)

    suspend fun play() {
        if (hasLanded) return
        growth.animateTo(1f, tween(260, easing = Settling))
        slam.slam(Slam.Grand)
        hasLanded = true
        // Losing the code can cut the turn short. That can't stop the words and buttons from coming in.
        coroutineScope { launch { if (hasCode) turnTo(180f) } }
        arrival.animateTo(1f, tween(300, easing = Settling))
    }

    /** Turns to the code when there is one, and back to the front when it goes away. */
    suspend fun codeIsThere(isThere: Boolean) {
        hasCode = isThere
        if (hasLanded) turnTo(if (isThere) 180f else 0f)
    }

    /** For a tap. Ignored while it's already turning. */
    suspend fun turnOver() {
        if (hasCode && !turn.isRunning) turnTo(if (showsCode) 0f else 180f)
    }

    private suspend fun turnTo(degrees: Float) {
        turn.animateTo(degrees, tween(460, easing = Turning))
    }

    private companion object {
        val Turning = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    }
}
