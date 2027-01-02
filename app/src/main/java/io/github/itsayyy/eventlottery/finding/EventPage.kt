package io.github.itsayyy.eventlottery.finding

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.unit.lerp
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
import io.github.itsayyy.eventlottery.data.ownerLeft
import io.github.itsayyy.eventlottery.organizing.ShownCode
import io.github.itsayyy.eventlottery.parts.BottomMessageArea
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the page can ask for. The screen around it does the rest. */
class EventPageTaps(
    val onBack: () -> Unit,
    val onEdit: () -> Unit,
    val onHowItWorks: () -> Unit,
    val onComments: () -> Unit,
    /** Only organizers have these. */
    val onRun: (RunTap) -> Unit,
    val onButton: (PageTap) -> Unit,
)

/** One card unit on this page and in the hand, so a card that opens stays the same size. */
internal val CARD_UNIT = 9.2.dp
internal val TOP_BAR = 48.dp
internal val ABOVE_CARD = 20.dp
internal val SIDES = 20.dp

/**
 * One event: its card, everything about it, and what this person can do right now. [inviteCode] is only asked for
 * while the organizer of a private event wants to show its QR code, because it makes a new one every time. With
 * [asksForCode] the card turns over to the code by itself. [arrival] brings the page in from wherever it was opened.
 */
@Composable
fun EventPage(
    state: EventPageState,
    now: Instant,
    taps: EventPageTaps,
    chooseSlam: (FoilWord) -> Slam = { Slam.Big },
    inviteCode: @Composable () -> ShownCode = { ShownCode.Making },
    asksForCode: Boolean = false,
    onCodeShown: () -> Unit = {},
    arrival: Arrival = remember { Arrival() },
) {
    val scroll = rememberScrollState()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val cardTop = statusBar + TOP_BAR + ABOVE_CARD
    // What the list knew, until the page knows more itself. A card whose poster wasn't there yet stays face down.
    val known = remember { arrival.opened?.takeIf { it.isFresh && it.face != null }?.details }
    val details = (state.details as? Live.Here)?.value ?: known.takeIf { state.details == Live.Loading }
    val picture = details?.let { rememberPicture(it, arrival.opened?.face?.picture) }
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

    val paper = Lottery.colors.page
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().drawBehind { drawRect(paper, alpha = arrival.fade()) }) {
            Box(Modifier.weight(1f)) {
                if (details != null && picture != null && words != null && turning.showsFront) {
                    val code = rememberEventCode(details, isOld, scroll, inviteCode)
                    LaunchedEffect(asksForCode, code != null) {
                        if (asksForCode && code != null) {
                            code.onShow()
                            onCodeShown()
                        }
                    }
                    OpenEvent(details, words, picture, code, scroll, cardTop, turning, arrival, chooseSlam, taps) { Comments(state.comments, now, taps.onComments) }
                } else {
                    FaceDown(state.details, isLoading = state.details == Live.Loading || details != null, cardTop, turning, arrival)
                }
                TopBar(
                    name = details?.event?.name.orEmpty(),
                    scroll = scroll,
                    statusBar = statusBar,
                    taps = taps,
                    canEdit = details?.standing is Standing.Organizer && !isOld,
                    modifier = Modifier.graphicsLayer { alpha = arrival.fadeOfWords() },
                )
                BottomMessageArea(Modifier.align(Alignment.BottomCenter), isAboveFoot = true)
            }
            when {
                words == null -> Box(Modifier.graphicsLayer { alpha = arrival.fadeOfWords() }) { NoEventFoot(state.details, onButton) }
                turning.showsFront -> Box(
                    Modifier.graphicsLayer {
                        translationY = size.height * max(1 - turning.arrived, arrival.stillBelow())
                        alpha = arrival.fadeOfWords()
                    },
                ) {
                    EventFoot(words, state.action, onButton)
                }
            }
        }
        GrowingCard(arrival)
    }
}

/** The event's own drawing, or its poster once that's unpacked. Until then it's [fromList], or null without one. */
@Composable
private fun rememberPicture(details: EventDetails, fromList: CardPicture?): CardPicture? {
    val event = details.event
    val drawn = CardPicture.Spade(event.dayText(), event.timeText(), SpadePosition.forEvent(event.id))
    val poster = details.poster ?: return fromList.takeIf { event.hasPoster } ?: drawn
    val image by produceState<Result<ImageBitmap?>?>(null, poster) {
        value = withContext(Dispatchers.Default) { Result.success(poster.unpack()) }
    }
    // A picture that can't be read is no reason to hide the event.
    val unpacked = image ?: return fromList
    return unpacked.getOrNull()?.let { CardPicture.Poster(it) } ?: drawn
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
    code: EventCode?,
    scroll: ScrollState,
    cardTop: Dp,
    turning: Turning,
    arrival: Arrival,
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
        val room = DpSize(maxWidth - SIDES * 2, CARD_UNIT * CARD_HEIGHT)
        val poster = (picture as? CardPicture.Poster)?.image
        val size = poster?.let { wholePosterSize(it.width, it.height, CARD_UNIT, room) } ?: DpSize(CARD_UNIT * CARD_WIDTH, CARD_UNIT * CARD_HEIGHT)
        // The code is on a normal card, so a wide poster's card grows a little while it turns.
        val height = if (code == null) size.height else lerp(size.height, CARD_UNIT * CARD_HEIGHT, code.turned)
        Box(Modifier.fillMaxSize().verticalScroll(scroll).graphicsLayer { translationY = slam.shake.toPx() }) {
            Box(Modifier.graphicsLayer { alpha = arrival.fade() }) { Table(height = cardTop + height - 44.dp) }
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(cardTop))
                val place = Modifier.align(Alignment.CenterHorizontally).arriving(arrival).turnedBy(turning)
                val card = @Composable { modifier: Modifier ->
                    SlammingCard(slam, size, if (details.standing == Standing.Removed) modifier.grey() else modifier) {
                        when {
                            poster == null -> EventCard(face, size.width, light = light)
                            // An organizer's tap turns the card over instead.
                            code != null -> WholePosterCard(face, CARD_UNIT, size, light = light)
                            else -> {
                                val seePoster = stringResource(R.string.see_poster)
                                val tap = Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = seePoster) {
                                    showsWholePoster = true
                                }
                                WholePosterCard(face, CARD_UNIT, size, tap, light)
                            }
                        }
                    }
                }
                if (code == null) card(place) else CardWithCode(code, event.name, height, place) { card(Modifier) }
                val arriving = Modifier.graphicsLayer {
                    alpha = min(turning.arrived, arrival.fadeOfWords())
                    translationY = 24.dp.toPx() * (1 - turning.arrived) + 36.dp.toPx() * arrival.stillBelow()
                }
                Column(arriving.padding(start = SIDES, end = SIDES, top = 22.dp, bottom = 24.dp)) {
                    if (code != null) CodeNotice(code, onShare = { taps.onRun(RunTap.ShareCode) })
                    Info(details, words, taps, code, comments)
                }
            }
        }
        if (showsWholePoster && poster != null) WholePoster(event.name, poster, onClose = { showsWholePoster = false })
    }
}

@Composable
private fun Info(details: EventDetails, words: PageWords, taps: EventPageTaps, code: EventCode?, comments: @Composable () -> Unit) {
    val event = details.event
    val type = MaterialTheme.typography
    val quiet = Lottery.colors.quietText
    Column {
        Text(event.name, Modifier.semantics { heading() }, style = type.displaySmall, lineHeight = 42.sp)
        Text(
            stringResource(R.string.day_and_time, event.dayText(), event.timeText().onOneLine()),
            Modifier.padding(top = 8.dp),
            style = type.titleMedium,
        )
        Text(event.place, color = quiet, style = type.bodyLarge)
        Text(if (event.priceCents == 0) stringResource(R.string.event_free) else priceText(event.priceCents), color = quiet, style = type.bodyLarge)
        TheDraw(details, words, taps)
        // A removed event only has to say that it's gone.
        if (details.standing != Standing.Removed) {
            val organizer = details.standing as? Standing.Organizer
            if (organizer != null && code != null) RunThisEvent(event, organizer, code.onShow, taps.onRun)
            AboutEvent(event, organizer?.role)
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
private fun AboutEvent(event: Event, role: OrganizerRole?) {
    val type = MaterialTheme.typography
    Spacer(Modifier.height(10.dp))
    Line()
    Spacer(Modifier.height(20.dp))
    if (event.description.isNotBlank()) Text(event.description, Modifier.padding(bottom = 10.dp), style = type.bodyLarge)
    val organizer = when {
        role == OrganizerRole.Owner -> stringResource(R.string.event_run_by_you)
        role == null -> stringResource(R.string.event_run_by, event.ownerName)
        event.ownerLeft -> stringResource(R.string.event_run_owner_left)
        else -> stringResource(R.string.event_run_by_with_you, event.ownerName)
    }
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
private fun TopBar(name: String, scroll: ScrollState, statusBar: Dp, taps: EventPageTaps, canEdit: Boolean, modifier: Modifier) {
    val nameLeaves = with(LocalDensity.current) { (ABOVE_CARD + CARD_UNIT * CARD_HEIGHT).toPx() }
    val isScrolled = scroll.value > 0
    Row(
        modifier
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
            // The bar is as high as its buttons, so large text needs all of that height.
            TextButton(taps.onEdit, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Text(stringResource(R.string.button_edit), color = Lottery.colors.onArea, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Nothing to show yet, or nothing at all, so the card stays face down. */
@Composable
private fun FaceDown(details: Live<EventDetails?>, isLoading: Boolean, cardTop: Dp, turning: Turning, arrival: Arrival) {
    val (title, text) = when {
        isLoading -> R.string.event_loading to null
        details is Live.Failed && details.why == Problem.NotAllowed -> R.string.event_hidden to R.string.event_hidden_details
        details is Live.Failed -> R.string.event_failed to R.string.event_failed_details
        else -> R.string.event_none to R.string.event_none_details
    }
    val moves = isLoading && remember { ValueAnimator.areAnimatorsEnabled() }
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.graphicsLayer { alpha = arrival.fade() }) { Table(height = cardTop + CARD_UNIT * CARD_HEIGHT - 44.dp) }
        Column(Modifier.fillMaxWidth().padding(top = cardTop)) {
            val place = Modifier.align(Alignment.CenterHorizontally).arriving(arrival).turnedBy(turning)
            CardBack(CARD_UNIT * CARD_WIDTH, if (moves) place.waiting() else place)
            val fading = Modifier.graphicsLayer { alpha = arrival.fadeOfWords() }
            Column(fading.padding(horizontal = SIDES, vertical = 22.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(stringResource(title), style = MaterialTheme.typography.displaySmall, lineHeight = 42.sp)
                text?.let {
                    Text(stringResource(it), Modifier.padding(top = 8.dp), color = Lottery.colors.quietText, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
