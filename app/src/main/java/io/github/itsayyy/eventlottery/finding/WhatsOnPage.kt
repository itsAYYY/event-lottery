package io.github.itsayyy.eventlottery.finding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.card.rememberCardLight
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant
import kotlin.math.max
import kotlinx.coroutines.delay

/** What the events list can ask for. The screen around it does the rest. */
class WhatsOnTaps(
    val onSearch: () -> Unit,
    val onScan: () -> Unit,
    /** Also continues an event that isn't finished. */
    val onCreate: () -> Unit,
    val onOpen: (eventId: String) -> Unit,
    val onJoin: (Event) -> Unit,
    val onLeave: (Event) -> Unit,
    val onThrowAway: () -> Unit,
    val onTryAgain: () -> Unit,
)

/** Gives the poster for an event's card. */
typealias PosterFor = @Composable (eventId: String, PosterSharpness) -> Live<CardPicture.Poster?>

/** The six that close soonest are in the hand, and the rest are below. */
private const val HAND_SIZE = 6

/** Events to join: a hand of cards to swipe through, and more of them below. */
@Composable
fun WhatsOnPage(state: WhatsOnState, now: Instant, taps: WhatsOnTaps, posterFor: PosterFor, chooseSlam: (FoilWord) -> Slam = { Slam.Big }) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // Nobody can tell a list that loads this fast from one that was already there.
    var hasWaited by remember { mutableStateOf(false) }
    val events = state.events
    LaunchedEffect(events == Live.Loading) {
        delay(if (events == Live.Loading) 200 else 1_000)
        hasWaited = events == Live.Loading
    }
    Box(Modifier.fillMaxSize().background(Lottery.colors.page)) {
        when {
            events is Live.Here && events.value.isNotEmpty() ->
                EventList(events.value, isOld = events.isOld, state, now, statusBar, hasWaited, taps, posterFor, chooseSlam)
            events == Live.Loading -> Moment(statusBar, taps, R.string.whats_on_loading, details = null, button = null) {
                if (hasWaited) FaceDownHand(isMoving = true)
            }
            // An empty copy from earlier says nothing about what's on now.
            events is Live.Failed && events.why == Problem.NoConnection || events is Live.Here && events.isOld ->
                Moment(statusBar, taps, R.string.whats_on_offline, R.string.whats_on_offline_details, R.string.button_try_again to taps.onTryAgain) {
                    FaceDownHand(isMoving = false)
                }
            events is Live.Failed ->
                Moment(statusBar, taps, R.string.whats_on_failed, R.string.whats_on_failed_details, R.string.button_try_again to taps.onTryAgain) {
                    FaceDownHand(isMoving = false)
                }
            else -> Moment(
                statusBar,
                taps,
                R.string.whats_on_empty,
                R.string.whats_on_empty_details,
                R.string.whats_on_create to taps.onCreate,
                // All the way under the empty place, because its thin lines only show up on the blue.
                tableBelowCard = 14.dp,
            ) {
                EmptyPlace(taps.onCreate)
            }
        }
        // Keeps the time and the battery readable while the list scrolls behind them.
        Box(Modifier.fillMaxWidth().height(statusBar).background(Lottery.colors.blueArea))
    }
}

@Composable
private fun EventList(
    events: List<ListedEvent>,
    isOld: Boolean,
    state: WhatsOnState,
    now: Instant,
    statusBar: Dp,
    hasWaited: Boolean,
    taps: WhatsOnTaps,
    posterFor: PosterFor,
    chooseSlam: (FoilWord) -> Slam,
) {
    val hand = events.take(HAND_SIZE)
    // Remembered by event, because the others move up when one closes.
    var frontId by rememberSaveable { mutableStateOf<String?>(null) }
    val front = hand.indexOfFirst { it.event.id == frontId }.takeIf { it >= 0 } ?: hand.firstToJoin()
    LaunchedEffect(hand[front].event.id) { frontId = hand[front].event.id }
    var slam by remember { mutableStateOf<SlamState?>(null) }
    // After loading, the words come in while the cards turn over.
    val arrival = remember { Animatable(if (hasWaited) 0f else 1f) }
    LaunchedEffect(Unit) { arrival.animateTo(1f, tween(280, easing = Settling)) }
    val arriving = Modifier.graphicsLayer {
        alpha = arrival.value
        translationY = 18.dp.toPx() * (1 - arrival.value)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenHeight = maxHeight
        val hasLargeText = LocalDensity.current.fontScale >= LARGE_TEXT
        val columns = max(if (hasLargeText) 2 else 3, ((maxWidth - SIDES * 2 + GRID_GAP) / (SMALLEST_CELL + GRID_GAP)).toInt())
        val cellWidth = (maxWidth - SIDES * 2 - GRID_GAP * (columns - 1)) / columns
        // The last place in the grid is an empty one, for an event of their own.
        val rows = (events.drop(HAND_SIZE) + null).chunked(columns)

        LazyColumn(
            Modifier.fillMaxSize().graphicsLayer { translationY = (slam?.shake ?: 0.dp).toPx() },
            contentPadding = PaddingValues(bottom = floatingBarSpace()),
        ) {
            // Above the rest, so the spades from a slam fly over the cards below.
            item(key = "hand") {
                HandAndDetails(
                    screenHeight = screenHeight,
                    topBar = { TopBar(statusBar, taps) },
                    hand = {
                        Hand(hand.map { it.event.id }, front, onFront = { frontId = hand[it].event.id }, onOpen = { taps.onOpen(hand[it].event.id) }, slam) { index, size ->
                            HandCard(hand[index], size, hasWaited, posterFor, chooseSlam, onSlamState = if (index == front) { { slam = it } } else null)
                        }
                    },
                    details = { Box(arriving) { Details(hand[front], isOld, state, now, taps) } },
                )
            }
            item(key = "strips") {
                Column(arriving.padding(horizontal = SIDES)) {
                    if (isOld) Strip(stringResource(R.string.whats_on_old))
                    if (state.hasUnfinishedEvent) {
                        Strip(stringResource(R.string.unfinished_event)) {
                            ButtonPair(
                                other = {
                                    TextButton(taps.onThrowAway, Modifier.height(52.dp)) {
                                        Text(stringResource(R.string.unfinished_throw_away), color = Lottery.colors.text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                    }
                                },
                                main = { PageButton(stringResource(R.string.unfinished_finish), ButtonLook.Blue, taps.onCreate) },
                            )
                        }
                    }
                    if (events.size > HAND_SIZE) {
                        Text(
                            stringResource(R.string.whats_on_more),
                            Modifier.padding(top = 14.dp).semantics { heading() },
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                }
            }
            items(rows, key = { row -> row.first()?.event?.id ?: "create" }) { row ->
                Row(arriving.padding(start = SIDES, end = SIDES, top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(GRID_GAP)) {
                    row.forEach { listed ->
                        if (listed != null) SmallCard(listed, cellWidth, now, posterFor, taps.onOpen) else CreateCell(cellWidth, taps.onCreate)
                    }
                }
            }
        }
    }
}

/** The soonest one they haven't joined and don't run, or the first when there's no such event. */
internal fun List<ListedEvent>.firstToJoin(): Int = indexOfFirst { !it.isInDraw && it.role == null }.coerceAtLeast(0)

private const val LARGE_TEXT = 1.3f
private val GRID_GAP = 13.5.dp
private val SMALLEST_CELL = 115.dp

/** Room for the floating bar, also on phones where the system's own buttons push it up. */
@Composable
private fun floatingBarSpace(): Dp = max(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(), 22.dp) + 88.dp

/**
 * The hand gets the height that's left between the top bar and the details, so on a small phone or with large
 * text it shrinks and Join stays above the floating bar.
 */
@Composable
private fun HandAndDetails(
    screenHeight: Dp,
    topBar: @Composable () -> Unit,
    hand: @Composable () -> Unit,
    details: @Composable () -> Unit,
    /** How far the blue table reaches below the front card. */
    tableBelowCard: Dp = -44.dp,
    smallestHand: Float = 0.6f,
) {
    val barSpace = floatingBarSpace()
    val density = LocalDensity.current
    // The tallest so far, so the cards don't change size when a longer date comes to the front.
    val tallest = remember(screenHeight, density) { intArrayOf(0) }
    Layout(
        content = {
            Table(HAND_HEIGHT)
            Box { hand() }
            Box { topBar() }
            Box { details() }
        },
        modifier = Modifier.zIndex(1f),
    ) { (table, cards, bar, text), constraints ->
        val width = constraints.maxWidth
        val barPlaced = bar.measure(Constraints.fixedWidth(width))
        val textPlaced = text.measure(Constraints.fixedWidth(width))
        tallest[0] = max(tallest[0], textPlaced.height)
        val top = barPlaced.height + ABOVE_CARD.roundToPx()
        val room = (screenHeight - barSpace + 16.dp).roundToPx() - top - tallest[0]
        val full = HAND_HEIGHT.roundToPx()
        val height = room.coerceIn((full * smallestHand).toInt(), full)
        val cardsPlaced = cards.measure(Constraints.fixed(width, height))
        val cardHeight = (CARD_UNIT * CARD_HEIGHT).toPx() * height / full
        val tablePlaced = table.measure(Constraints.fixed(width, (top + cardHeight + tableBelowCard.toPx()).toInt()))
        layout(width, top + height + textPlaced.height) {
            tablePlaced.placeRelative(0, 0)
            barPlaced.placeRelative(0, 0)
            textPlaced.placeRelative(0, top + height)
            cardsPlaced.placeRelative(0, top)
        }
    }
}

@Composable
private fun TopBar(statusBar: Dp, taps: WhatsOnTaps) {
    val ink = Lottery.colors.onArea
    Row(Modifier.fillMaxWidth().padding(top = statusBar, start = SIDES, end = 8.dp).height(TOP_BAR), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.whats_on_title),
            Modifier.weight(1f).semantics { heading() },
            color = ink,
            style = MaterialTheme.typography.displaySmall,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 36.sp),
        )
        for ((lines, name, onTap) in listOf(
            Triple(SearchIcon, R.string.whats_on_search, taps.onSearch),
            Triple(ScanIcon, R.string.whats_on_scan, taps.onScan),
            Triple(NewCardIcon, R.string.whats_on_create, taps.onCreate),
        )) {
            val label = stringResource(name)
            IconButton(onTap, Modifier.size(48.dp).semantics { contentDescription = label }) { DrawnIcon(lines, ink, 25.dp) }
        }
    }
}

private val SearchIcon = pathOf("M18 11A7 7 0 1 1 4 11A7 7 0 1 1 18 11zM16.5 16.5L21 21")
private val ScanIcon = pathOf(
    "M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3M8 8h3v3H8zM14 14h2v2h-2zM14 8h2M8 14v2",
)
private val NewCardIcon = pathOf(
    "M7.5 3H16.5A2.5 2.5 0 0 1 19 5.5V18.5A2.5 2.5 0 0 1 16.5 21H7.5A2.5 2.5 0 0 1 5 18.5V5.5A2.5 2.5 0 0 1 7.5 3zM12 8.5v7M8.5 12h7",
)

/** What's printed on an event's card. Null while its poster is on the way. */
@Composable
private fun faceOf(event: Event, foil: FoilWord?, sharpness: PosterSharpness, posterFor: PosterFor): CardFace? {
    val drawn = CardPicture.Spade(event.dayText(), event.timeText(), SpadePosition.forEvent(event.id))
    val poster = if (event.hasPoster) posterFor(event.id, sharpness) else Live.Here(null)
    if (poster == Live.Loading) return null
    // A poster that won't load is no reason to hide the event.
    return CardFace(event.name, event.spots, (poster as? Live.Here)?.value ?: drawn, foil)
}

/** One card in the hand. It lies face down until its poster is there. [onSlamState] is only for the front one. */
@Composable
private fun HandCard(
    listed: ListedEvent,
    size: DpSize,
    hasWaited: Boolean,
    posterFor: PosterFor,
    chooseSlam: (FoilWord) -> Slam,
    onSlamState: ((SlamState) -> Unit)?,
) {
    val light = rememberCardLight()
    val slam = rememberSlamState(if (listed.isInDraw) FoilWord.InDraw else null, light, chooseSlam, beforeSlam = {})
    if (onSlamState != null) SideEffect { onSlamState(slam) }
    val face = faceOf(listed.event, slam.foil, PosterSharpness.BigCard, posterFor)
    val turning = rememberTurning(isReady = face != null, hasWaited)
    SlammingCard(slam, size, Modifier.turnedBy(turning)) {
        if (face != null && turning.showsFront) {
            EventCard(face, size.width, light = light)
        } else {
            CardBack(size.width, Modifier.semantics { contentDescription = listed.event.name })
        }
    }
}

/** About the event in front, and the button to join it. */
@Composable
private fun Details(listed: ListedEvent, isOld: Boolean, state: WhatsOnState, now: Instant, taps: WhatsOnTaps) {
    val event = listed.event
    val type = MaterialTheme.typography
    val timeLeft = stringResource(R.string.event_time_left, timeLeft(now, event.registrationClosesAt.toDate().toInstant()).text())
    Column(Modifier.padding(horizontal = SIDES)) {
        Text(event.name, Modifier.semantics { heading() }, style = type.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(stringResource(R.string.day_and_time, event.dayText(), event.timeText().onOneLine()), style = type.bodyMedium)
        val words = @Composable {
            Column {
                Text(
                    stringResource(R.string.whats_on_spots_waiting, spotsText(event.spots), numberText(event.waitingCount)),
                    color = Lottery.colors.quietText,
                    style = type.bodySmall,
                )
                Text(
                    when {
                        listed.isInDraw -> stringResource(R.string.whats_on_in_draw, timeLeft)
                        listed.role == OrganizerRole.Owner -> stringResource(R.string.whats_on_yours, timeLeft)
                        listed.role == OrganizerRole.CoOrganizer -> stringResource(R.string.whats_on_helping, timeLeft)
                        else -> timeLeft
                    },
                    color = if (listed.isInDraw) Lottery.colors.burgundyText else Lottery.colors.quietText,
                    style = type.bodySmall,
                    fontWeight = if (listed.isInDraw || listed.role != null) FontWeight.Bold else null,
                )
                // Takes the width of the longest words there can be, so the button stays where it is after joining.
                Text(stringResource(R.string.whats_on_in_draw, timeLeft), Modifier.onlyWidth(), style = type.bodySmall, fontWeight = FontWeight.Bold)
            }
        }
        // Joining needs a connection, and the line below already says there is none.
        if (isOld) words() else WordsAndButton(buttonWidth = 146.dp, words) { DetailsButton(listed, state, taps) }
    }
}

@Composable
private fun DetailsButton(listed: ListedEvent, state: WhatsOnState, taps: WhatsOnTaps) {
    val event = listed.event
    val isWorking = state.action.isBusy && state.actingOn == event.id
    val text = when {
        isWorking && state.action == Action.FindingPhone -> R.string.button_finding
        isWorking -> R.string.button_working
        listed.isInDraw -> R.string.button_leave
        listed.role != null -> R.string.whats_on_see_event
        else -> R.string.button_join
    }
    PageButton(
        text = stringResource(text),
        look = if (listed.isInDraw || listed.role != null) ButtonLook.BlueOutline else ButtonLook.Blue,
        onClick = {
            when {
                listed.isInDraw -> taps.onLeave(event)
                listed.role != null -> taps.onOpen(event.id)
                else -> taps.onJoin(event)
            }
        },
        enabled = !state.action.isBusy,
    )
}

private fun Modifier.onlyWidth() = alpha(0f).clearAndSetSemantics {}.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, 0) { placeable.place(0, 0) }
}

/** One card below the hand, with its name and how much time there is. */
@Composable
private fun SmallCard(listed: ListedEvent, width: Dp, now: Instant, posterFor: PosterFor, onOpen: (String) -> Unit) {
    val event = listed.event
    val face = faceOf(event, if (listed.isInDraw) FoilWord.InDraw else null, PosterSharpness.SmallCard, posterFor)
    val turning = rememberTurning(isReady = face != null)
    val timeLeft = timeLeft(now, event.registrationClosesAt.toDate().toInstant()).text()
    Cell(width, stringResource(R.string.whats_on_open), onTap = { onOpen(event.id) }) { cardSize ->
        Box(Modifier.turnedBy(turning)) {
            if (face != null && turning.showsFront) {
                EventCard(face, cardSize.width)
            } else {
                CardBack(cardSize.width, Modifier.semantics { contentDescription = event.name })
            }
        }
        // The card already says its name to a screen reader.
        CellName(event.name, Modifier.clearAndSetSemantics {})
        val isBold = listed.isInDraw || listed.role != null
        Text(
            when {
                listed.isInDraw -> stringResource(R.string.event_in_draw)
                listed.role == OrganizerRole.Owner -> stringResource(R.string.event_yours)
                listed.role == OrganizerRole.CoOrganizer -> stringResource(R.string.whats_on_co_organizer)
                else -> stringResource(R.string.whats_on_spots_time, spotsText(event.spots), timeLeft.onOneLine())
            },
            color = if (listed.isInDraw) Lottery.colors.burgundyText else Lottery.colors.quietText,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isBold) FontWeight.Bold else null,
        )
    }
}

@Composable
private fun CreateCell(width: Dp, onCreate: () -> Unit) = Cell(width, label = null, onCreate) { cardSize ->
    Box(Modifier.size(cardSize).dashedCard(Lottery.colors.quietText, line = 2.dp, corner = 8.dp), contentAlignment = Alignment.Center) {
        DrawnIcon(PlusIcon, Lottery.colors.blueText, 25.dp, thickness = 2.4f)
    }
    CellName(stringResource(R.string.whats_on_create))
}

@Composable
private fun CellName(name: String, modifier: Modifier = Modifier) =
    Text(name, modifier.padding(top = 9.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)

/** A place in the grid that shrinks a little while it's pressed. */
@Composable
private fun Cell(width: Dp, label: String?, onTap: () -> Unit, content: @Composable (cardSize: DpSize) -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val isPressed by touches.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.96f else 1f, label = "press")
    Column(
        Modifier
            .width(width)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(touches, indication = null, onClickLabel = label, role = Role.Button, onClick = onTap),
    ) {
        content(DpSize(width, width * (CARD_HEIGHT / CARD_WIDTH)))
    }
}

private fun Modifier.dashedCard(color: Color, line: Dp, corner: Dp) = drawBehind {
    val thickness = line.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(thickness / 2, thickness / 2),
        size = Size(size.width - thickness, size.height - thickness),
        cornerRadius = CornerRadius(corner.toPx()),
        style = Stroke(thickness, pathEffect = PathEffect.dashPathEffect(floatArrayOf(thickness * 3, thickness * 2))),
    )
}

/** Something to know about the whole list, and maybe what to do about it. */
@Composable
private fun Strip(text: String, buttons: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.padding(top = 16.dp).fillMaxWidth().background(Lottery.colors.raised, Lottery.shapes.button).padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
        buttons?.invoke()
    }
}

/** The list without a list: loading, a problem, or nothing on. [picture] goes where the hand would be. */
@Composable
private fun Moment(
    statusBar: Dp,
    taps: WhatsOnTaps,
    title: Int,
    details: Int?,
    button: Pair<Int, () -> Unit>?,
    tableBelowCard: Dp = -44.dp,
    picture: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val screenHeight = maxHeight
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = floatingBarSpace())) {
        HandAndDetails(
            screenHeight = screenHeight,
            topBar = { TopBar(statusBar, taps) },
            hand = picture,
            details = {
                Column(
                    Modifier.fillMaxWidth().padding(start = SIDES, end = SIDES, top = tableBelowCard.coerceAtLeast(0.dp)).semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val type = MaterialTheme.typography
                    Text(stringResource(title), Modifier.semantics { heading() }, style = type.headlineLarge, textAlign = TextAlign.Center)
                    details?.let {
                        val quiet = Lottery.colors.quietText
                        Text(stringResource(it), Modifier.padding(top = 8.dp), color = quiet, style = type.bodyLarge, textAlign = TextAlign.Center)
                    }
                    button?.let { (text, onTap) ->
                        PageButton(stringResource(text), ButtonLook.Blue, onTap, Modifier.padding(top = 20.dp).widthIn(min = 200.dp))
                    }
                }
            },
            tableBelowCard = tableBelowCard,
            // There's nothing on these cards to read, so they can get smaller than the ones with events.
            smallestHand = 0.4f,
        )
    }
}

/** Three cards from the back, while there's nothing to turn over yet. */
@Composable
private fun FaceDownHand(isMoving: Boolean) = Box(Modifier.clearAndSetSemantics {}) {
    Hand(listOf("left", "middle", "right"), front = 1, onFront = {}, onOpen = {}, slam = null) { index, size ->
        CardBack(size.width, if (isMoving) Modifier.waiting(delayMilliseconds = index * 120) else Modifier)
    }
}

@Composable
private fun EmptyPlace(onCreate: () -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
    val unit = CARD_UNIT * (maxHeight / HAND_HEIGHT)
    val label = stringResource(R.string.whats_on_create)
    Box(
        Modifier
            .size(unit * CARD_WIDTH, unit * CARD_HEIGHT)
            .dashedCard(Lottery.colors.onArea.copy(alpha = 0.6f), line = 2.5.dp, corner = 14.dp)
            .clickable(role = Role.Button, onClick = onCreate)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        DrawnIcon(PlusIcon, Lottery.colors.onArea, unit * 6, thickness = 2.4f)
    }
}
