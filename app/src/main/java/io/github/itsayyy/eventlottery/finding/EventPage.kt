package io.github.itsayyy.eventlottery.finding

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.card.WholePosterCard
import io.github.itsayyy.eventlottery.card.rememberCardLight
import io.github.itsayyy.eventlottery.card.wholePosterSize
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the page can ask for. The screen around it does the rest. */
class EventPageTaps(
    val onBack: () -> Unit,
    val onEdit: () -> Unit,
    val onHowItWorks: () -> Unit,
    val onComments: () -> Unit,
    val onButton: (PageTap) -> Unit,
)

/** One card unit on this page, the same as on the events list. */
private val UNIT = 9.2.dp
private val TOP_BAR = 48.dp
private val ABOVE_CARD = 20.dp
private val SIDES = 20.dp

/** One event: its card, everything about it, and what this person can do right now. */
@Composable
fun EventPage(state: EventPageState, now: Instant, taps: EventPageTaps, chooseSlam: (FoilWord) -> Slam = { Slam.Big }) {
    val scroll = rememberScrollState()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val cardTop = statusBar + TOP_BAR + ABOVE_CARD
    val details = (state.details as? Live.Here)?.value
    val picture = details?.let { rememberPicture(it) }
    val isOld = (state.details as? Live.Here)?.isOld == true

    // Asking stops by itself once the answer is in, because then they stand somewhere else.
    var isAsking by rememberSaveable(details?.standing.toString()) { mutableStateOf(false) }
    var justLeft by rememberSaveable { mutableStateOf(false) }
    val words = details?.let { wordsFor(it, now, isOld, isAsking, justLeft) }
    val onButton: (PageTap) -> Unit = { tap ->
        when (tap) {
            PageTap.AskFirst -> isAsking = true
            PageTap.Cancel -> isAsking = false
            else -> {
                if (tap == PageTap.Join || tap == PageTap.Leave) justLeft = tap == PageTap.Leave
                taps.onButton(tap)
            }
        }
    }

    val turning = rememberTurning(isReady = details != null && picture != null)

    Column(Modifier.fillMaxSize().background(Lottery.colors.page)) {
        Box(Modifier.weight(1f)) {
            if (details != null && picture != null && words != null && turning.showsFront) {
                OpenEvent(details, words, picture, scroll, cardTop, turning, chooseSlam, taps) { Comments(state.comments, now, taps.onComments) }
            } else {
                FaceDown(state.details, isLoading = state.details == Live.Loading || details != null, cardTop, turning)
            }
            TopBar(
                name = details?.event?.name.orEmpty(),
                scroll = scroll,
                statusBar = statusBar,
                taps = taps,
                canEdit = details?.standing == Standing.Organizer && !isOld,
            )
        }
        when {
            words == null -> NoEventFoot(state.details, onButton)
            turning.showsFront -> Box(Modifier.graphicsLayer { translationY = size.height * (1 - turning.arrived) }) {
                EventFoot(words, state.action, onButton)
            }
        }
    }
}

/** The event's own drawing, or its poster once that's unpacked. Null until then. */
@Composable
private fun rememberPicture(details: EventDetails): CardPicture? {
    val event = details.event
    val drawn = CardPicture.Spade(event.dayText(), event.timeText(), SpadePosition.forEvent(event.id))
    val poster = details.poster ?: return drawn
    val image by produceState<Result<ImageBitmap?>?>(null, poster) {
        value = withContext(Dispatchers.Default) { Result.success(poster.unpack()) }
    }
    // A picture that can't be read is no reason to hide the event.
    return image?.let { unpacked -> unpacked.getOrNull()?.let { CardPicture.Poster(it) } ?: drawn }
}

private fun Poster.unpack(): ImageBitmap? {
    val bytes = image.toBytes()
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}

@Composable
private fun OpenEvent(
    details: EventDetails,
    words: PageWords,
    picture: CardPicture,
    scroll: ScrollState,
    cardTop: Dp,
    turning: Turning,
    chooseSlam: (FoilWord) -> Slam,
    taps: EventPageTaps,
    comments: @Composable () -> Unit,
) {
    val event = details.event
    var showsWholePoster by rememberSaveable { mutableStateOf(false) }
    val light = rememberCardLight()
    val slam = rememberSlamState(details.standing.foil, light, chooseSlam, beforeSlam = { scroll.animateScrollTo(0) })
    val face = CardFace(event.name, event.spots, picture, slam.foil)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = DpSize(maxWidth - SIDES * 2, UNIT * CARD_HEIGHT)
        val poster = (picture as? CardPicture.Poster)?.image
        val size = poster?.let { wholePosterSize(it.width, it.height, UNIT, room) } ?: DpSize(UNIT * CARD_WIDTH, UNIT * CARD_HEIGHT)
        Box(Modifier.fillMaxSize().verticalScroll(scroll).graphicsLayer { translationY = slam.shake.toPx() }) {
            Table(height = cardTop + size.height - 44.dp)
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(cardTop))
                val place = Modifier.align(Alignment.CenterHorizontally).turnedBy(turning)
                SlammingCard(slam, size, if (details.standing == Standing.Removed) place.grey() else place) {
                    if (poster == null) {
                        EventCard(face, size.width, light = light)
                    } else {
                        val seePoster = stringResource(R.string.see_poster)
                        val tap = Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = seePoster) {
                            showsWholePoster = true
                        }
                        WholePosterCard(face, UNIT, size, tap, light)
                    }
                }
                val arriving = Modifier.graphicsLayer {
                    alpha = turning.arrived
                    translationY = 24.dp.toPx() * (1 - turning.arrived)
                }
                Info(details, words, taps, arriving.padding(start = SIDES, end = SIDES, top = 22.dp, bottom = 24.dp), comments)
            }
        }
        if (showsWholePoster && poster != null) WholePoster(event.name, poster, onClose = { showsWholePoster = false })
    }
}

@Composable
private fun Info(details: EventDetails, words: PageWords, taps: EventPageTaps, modifier: Modifier, comments: @Composable () -> Unit) {
    val event = details.event
    val type = MaterialTheme.typography
    val quiet = Lottery.colors.quietText
    Column(modifier) {
        Text(event.name, Modifier.semantics { heading() }, style = type.displaySmall, lineHeight = 42.sp)
        Text(
            stringResource(R.string.day_and_time, event.dayText(), event.timeText()),
            Modifier.padding(top = 8.dp),
            style = type.titleMedium,
        )
        Text(event.place, color = quiet, style = type.bodyLarge)
        Text(if (event.priceCents == 0) stringResource(R.string.event_free) else priceText(event.priceCents), color = quiet, style = type.bodyLarge)
        TheDraw(details, words, taps)
        // A removed event only has to say that it's gone.
        if (details.standing != Standing.Removed) {
            AboutEvent(event, isOrganizer = details.standing == Standing.Organizer)
            comments()
        }
    }
}

@Composable
private fun TheDraw(details: EventDetails, words: PageWords, taps: EventPageTaps) {
    val type = MaterialTheme.typography
    val quiet = Lottery.colors.quietText
    Spacer(Modifier.height(22.dp))
    Line()
    Text(words.headline, Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() }, style = type.titleLarge)
    words.details?.let { Text(it, color = quiet, style = type.bodyLarge) }
    val standing = details.standing
    if (details.event.needsLocation && standing is Standing.NotIn && standing.registration in listOf(Registration.Open, Registration.NotOpenYet)) {
        Text(stringResource(R.string.event_location_needed), color = quiet, style = type.bodyLarge)
    }
    if (standing != Standing.Removed) {
        PageLink(stringResource(R.string.event_how_it_works), taps.onHowItWorks)
    }
}

@Composable
private fun AboutEvent(event: Event, isOrganizer: Boolean) {
    val type = MaterialTheme.typography
    Spacer(Modifier.height(10.dp))
    Line()
    Spacer(Modifier.height(20.dp))
    if (event.description.isNotBlank()) Text(event.description, Modifier.padding(bottom = 10.dp), style = type.bodyLarge)
    val organizer = if (isOrganizer) stringResource(R.string.event_run_by_you) else stringResource(R.string.event_run_by, event.ownerName)
    Text(organizer, color = Lottery.colors.quietText, style = type.bodyLarge)
}

/** The last two, oldest first, so a question comes before its answer. The rest have their own screen. */
@Composable
private fun Comments(comments: Live<List<Comment>>, now: Instant, onOpen: () -> Unit) {
    val type = MaterialTheme.typography
    val quiet = Lottery.colors.quietText
    val all = (comments as? Live.Here)?.value
    Spacer(Modifier.height(20.dp))
    Line()
    Text(stringResource(R.string.comments), Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() }, style = type.titleLarge)
    if (all?.isEmpty() == true) Text(stringResource(R.string.comments_none), color = quiet, style = type.bodyLarge)
    if (comments is Live.Failed) Text(stringResource(R.string.comments_failed), color = quiet, style = type.bodyLarge)
    all.orEmpty().take(SHOWN_COMMENTS).reversed().forEach { comment ->
        Column(Modifier.padding(top = 10.dp).semantics(mergeDescendants = true) {}) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(comment.authorName, Modifier.weight(1f, fill = false), style = type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val posted = comment.createdAt?.toDate()?.toInstant() ?: now
                Text(posted.agoText(now), color = quiet, style = type.bodySmall)
            }
            Text(comment.text, style = type.bodyLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
    val count = all?.size ?: 0
    PageLink(if (count > SHOWN_COMMENTS) stringResource(R.string.comments_all, numberText(count)) else stringResource(R.string.comments_add), onOpen)
}

private const val SHOWN_COMMENTS = 2

/** Clear while the card is in view. Once the page scrolls, it turns blue and the event's name comes in. */
@Composable
private fun TopBar(name: String, scroll: ScrollState, statusBar: Dp, taps: EventPageTaps, canEdit: Boolean) {
    val nameLeaves = with(LocalDensity.current) { (ABOVE_CARD + UNIT * CARD_HEIGHT).toPx() }
    val isScrolled = scroll.value > 0
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (isScrolled) Lottery.colors.blueArea else Color.Transparent)
            .padding(top = statusBar, start = SIDES - 10.dp, end = 8.dp)
            .height(TOP_BAR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(stringResource(R.string.back), taps.onBack, points = BackArrow)
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            AnimatedVisibility(scroll.value > nameLeaves, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
                Text(
                    name,
                    // A screen reader already knows the name from the page itself.
                    Modifier.clearAndSetSemantics {},
                    color = Lottery.colors.onArea,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (canEdit) {
            TextButton(taps.onEdit) {
                Text(stringResource(R.string.button_edit), color = Lottery.colors.onArea, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Nothing to show yet, or nothing at all, so the card stays face down. */
@Composable
private fun FaceDown(details: Live<EventDetails?>, isLoading: Boolean, cardTop: Dp, turning: Turning) {
    val (title, text) = when {
        isLoading -> R.string.event_loading to null
        details is Live.Failed && details.why == Problem.NotAllowed -> R.string.event_hidden to R.string.event_hidden_details
        details is Live.Failed -> R.string.event_failed to R.string.event_failed_details
        else -> R.string.event_none to R.string.event_none_details
    }
    val moves = isLoading && remember { ValueAnimator.areAnimatorsEnabled() }
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Table(height = cardTop + UNIT * CARD_HEIGHT - 44.dp)
        Column(Modifier.fillMaxWidth().padding(top = cardTop)) {
            val place = Modifier.align(Alignment.CenterHorizontally).turnedBy(turning)
            CardBack(UNIT * CARD_WIDTH, if (moves) place.waiting() else place)
            Column(Modifier.padding(horizontal = SIDES, vertical = 22.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(stringResource(title), style = MaterialTheme.typography.displaySmall, lineHeight = 42.sp)
                text?.let {
                    Text(stringResource(it), Modifier.padding(top = 8.dp), color = Lottery.colors.quietText, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** Lifts the card a little and puts it down again, for as long as it takes. */
@Composable
private fun Modifier.waiting(): Modifier {
    val lift by rememberInfiniteTransition(label = "waiting").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750, easing = EaseInOut), RepeatMode.Reverse),
        label = "lift",
    )
    return graphicsLayer {
        translationY = -7.dp.toPx() * lift
        rotationZ = -1.2f * lift
    }
}

/** The card that lay face down while the event was loading, turning over once it's here. */
@Stable
private class Turning(isReady: Boolean) {
    var showsFront by mutableStateOf(isReady)
        private set
    private val turn = Animatable(0f)
    private val arrival = Animatable(1f)
    private var hasWaited = false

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

@Composable
private fun rememberTurning(isReady: Boolean): Turning {
    val turning = remember { Turning(isReady) }
    LaunchedEffect(isReady) { turning.follow(isReady) }
    return turning
}

private fun Modifier.turnedBy(turning: Turning) = graphicsLayer {
    rotationY = turning.degrees
    translationY = -20.dp.toPx() * abs(turning.degrees) / 90
    cameraDistance = farAway()
}

private val Settling = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
