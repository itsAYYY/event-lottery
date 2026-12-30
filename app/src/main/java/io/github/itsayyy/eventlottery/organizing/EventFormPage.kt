package io.github.itsayyy.eventlottery.organizing

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.card.spadePath
import io.github.itsayyy.eventlottery.finding.BackArrow
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.LineIcon
import io.github.itsayyy.eventlottery.finding.Table
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.LocalDate
import java.time.ZoneId

/** A small card, so there's room for the form. The event page's card is 9.2. */
internal val SMALL_UNIT = 5.04.dp
internal val TOP_BAR = 48.dp
private val CARD_TOP = TOP_BAR + 4.dp
internal val SMALL_TABLE = TOP_BAR + 140.dp
internal val SIDES = 20.dp

/**
 * The four steps, with the event's card above them. Creating and changing an event only differ in what comes
 * [underStep] and in the [foot].
 */
@Composable
internal fun EventFormPage(
    title: String,
    eventId: String,
    filled: FormState,
    poster: PlacedPoster?,
    today: LocalDate,
    taps: FormTaps,
    underStep: @Composable (FormStep) -> Unit = {},
    foot: @Composable () -> Unit,
) {
    val scroll = rememberScrollState()
    val places = remember { FieldPlaces() }
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LaunchedEffect(filled.step) { if (filled.jumpTo == null) scroll.scrollTo(0) }
    LaunchedEffect(filled.jumpTo) {
        val field = filled.jumpTo ?: return@LaunchedEffect
        // The step with the mistake may have only just opened.
        withFrameNanos { }
        places.goTo(field)
        taps.onJumped()
    }

    Column(Modifier.fillMaxSize().background(Lottery.colors.page).imePadding()) {
        Box(Modifier.weight(1f)) {
            Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
                Table(height = statusBar + SMALL_TABLE)
                Column(Modifier.fillMaxWidth().padding(top = statusBar + CARD_TOP)) {
                    EventCard(filled.form.cardFace(eventId, poster), SMALL_UNIT * CARD_WIDTH, Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(20.dp))
                    Steps(filled, today, places, taps, underStep)
                }
            }
            TopBar(title, filled.step, scroll, statusBar, taps.onBack)
        }
        foot()
    }
}

/** The card as far as it's filled in. The spade is already where it'll be once the event is out. */
@Composable
internal fun EventForm.cardFace(eventId: String, poster: PlacedPoster? = null) = CardFace(
    name = name.ifBlank { stringResource(R.string.create_unnamed) },
    spots = spots.toIntOrNull() ?: 0,
    picture = poster?.onCard() ?: CardPicture.Spade(
        day = date?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.dayText().orEmpty(),
        time = time?.text().orEmpty(),
        position = SpadePosition.forEvent(eventId),
    ),
)

@Composable
private fun Steps(filled: FormState, today: LocalDate, places: FieldPlaces, taps: FormTaps, under: @Composable (FormStep) -> Unit) {
    val slide = with(LocalDensity.current) { 46.dp.roundToPx() }
    AnimatedContent(
        targetState = filled.step,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            val arriving = slideInHorizontally(tween(STEP_MILLISECONDS, easing = Settling)) { slide * direction } +
                fadeIn(tween(STEP_MILLISECONDS, easing = Settling))
            // The old step goes at once, so two of them are never mixed up.
            arriving togetherWith ExitTransition.None using null
        },
        label = "step",
    ) { step ->
        Column(Modifier.padding(start = SIDES, end = SIDES, bottom = 24.dp)) {
            FormStepContent(step, filled.form, filled.shownProblems, today, places, taps)
            under(step)
        }
    }
}

/** Clear over the table, and blue once the page scrolls under it. */
@Composable
private fun TopBar(title: String, step: FormStep, scroll: ScrollState, statusBar: Dp, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (scroll.value > 0) Lottery.colors.blueArea else Color.Transparent)
            .padding(top = statusBar, start = SIDES - 10.dp, end = SIDES)
            .height(TOP_BAR),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        LineIcon(stringResource(R.string.back), onBack, points = BackArrow)
        // The bar never grows. With large text the letters still fit, but not the empty space above and below them.
        Text(title, Modifier.wrapContentHeight(unbounded = true), Lottery.colors.onArea, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.weight(1f))
        StepSpades(step)
    }
}

/** One spade for each step. The ones you've reached are solid, and the one you're on is bigger. */
@Composable
private fun StepSpades(step: FormStep) {
    val count = FormStep.entries.size
    val description = stringResource(R.string.create_step, step.ordinal + 1, count)
    Row(
        Modifier.clearAndSetSemantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
        Arrangement.spacedBy(7.dp),
    ) {
        FormStep.entries.forEach { each ->
            val strength by animateFloatAsState(if (each <= step) 1f else 0.38f, tween(200), label = "reached")
            val zoom by animateFloatAsState(if (each == step) 1.25f else 1f, tween(200), label = "here")
            val color = Lottery.colors.onArea
            Spacer(
                Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        alpha = strength
                        scaleX = zoom
                        scaleY = zoom
                    }
                    .drawWithCache {
                        val spade = spadePath()
                        val share = size.width / 100
                        onDrawBehind {
                            withTransform({ scale(share, share, pivot = Offset.Zero) }) { drawPath(spade, color) }
                        }
                    },
            )
        }
    }
}

/** Stays at the bottom while the page scrolls, above the keyboard. */
@Composable
internal fun FootArea(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().background(Lottery.colors.page)) {
        Line()
        Column(Modifier.navigationBarsPadding().padding(start = SIDES, end = SIDES, top = 16.dp, bottom = 20.dp)) { content() }
    }
}

private const val STEP_MILLISECONDS = 240
internal val Settling = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
