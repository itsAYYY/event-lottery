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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.semantics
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
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.LineIcon
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Table
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.LocalDate
import java.time.ZoneId

/** Everything the create page can ask for. */
class CreateEventTaps(
    val form: FormTaps,
    val onBack: () -> Unit,
    val onNext: () -> Unit,
    val onCreate: () -> Unit,
    val onStartOver: () -> Unit,
    val onOpenProfile: () -> Unit,
    val onJumped: () -> Unit,
)

/** A small card, so there's room for the form. The event page's card is 9.2. */
internal val SMALL_UNIT = 5.04.dp
internal val TOP_BAR = 48.dp
private val CARD_TOP = TOP_BAR + 4.dp
internal val SMALL_TABLE = TOP_BAR + 140.dp
internal val SIDES = 20.dp

/** The organizer makes a card. It lies on the table and fills in while they answer four short questions. */
@Composable
fun CreateEventPage(state: CreateEventState, today: LocalDate, taps: CreateEventTaps) {
    val scroll = rememberScrollState()
    val places = remember { FieldPlaces() }
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LaunchedEffect(state.step) { if (state.jumpTo == null) scroll.scrollTo(0) }
    LaunchedEffect(state.jumpTo) {
        val field = state.jumpTo ?: return@LaunchedEffect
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
                    EventCard(state.cardFace(), SMALL_UNIT * CARD_WIDTH, Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(20.dp))
                    Steps(state, today, places, taps)
                }
            }
            TopBar(state.step, scroll, statusBar, taps.onBack)
        }
        Foot(state, taps)
    }
}

/** The card as far as it's filled in. The spade is already where it'll be once the event is out. */
@Composable
internal fun CreateEventState.cardFace() = CardFace(
    name = form.name.ifBlank { stringResource(R.string.create_unnamed) },
    spots = form.spots.toIntOrNull() ?: 0,
    picture = CardPicture.Spade(
        day = form.date?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.dayText().orEmpty(),
        time = form.time?.text().orEmpty(),
        position = SpadePosition.forEvent(eventId),
    ),
)

@Composable
private fun Steps(state: CreateEventState, today: LocalDate, places: FieldPlaces, taps: CreateEventTaps) {
    val slide = with(LocalDensity.current) { 46.dp.roundToPx() }
    AnimatedContent(
        targetState = state.step,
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
            FormStepContent(step, state.form, state.shownProblems, today, places, taps.form)
            if (step == FormStep.About && state.wasKept) {
                TextButton(taps.onStartOver, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(stringResource(R.string.create_start_over), color = Lottery.colors.text, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** Clear over the table, and blue once the page scrolls under it. */
@Composable
private fun TopBar(step: FormStep, scroll: ScrollState, statusBar: Dp, onBack: () -> Unit) {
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
        Text(stringResource(R.string.create_title), color = Lottery.colors.onArea, style = MaterialTheme.typography.titleLarge)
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

@Composable
private fun Foot(state: CreateEventState, taps: CreateEventTaps) {
    val failure = (state.progress as? Progress.Failed)?.why
    FootArea {
        val status = when (failure) {
            null -> null
            Saving.Reason.NoConnection -> R.string.create_offline
            Saving.Reason.NoProfile -> R.string.create_needs_name
            Saving.Reason.EventChanged, Saving.Reason.SomethingElse -> R.string.problem_else
        }
        if (status != null) {
            Text(
                stringResource(status),
                Modifier.padding(bottom = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.labelLarge,
            )
        }
        val (text, onClick) = when {
            state.progress == Progress.Busy -> R.string.button_creating to {}
            failure == Saving.Reason.NoProfile -> R.string.profile_yes to taps.onOpenProfile
            failure != null -> R.string.button_try_again to taps.onCreate
            state.step == FormStep.entries.last() -> R.string.button_create to taps.onCreate
            else -> R.string.button_next to taps.onNext
        }
        PageButton(stringResource(text), ButtonLook.Blue, onClick, Modifier.fillMaxWidth(), enabled = state.progress != Progress.Busy)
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
