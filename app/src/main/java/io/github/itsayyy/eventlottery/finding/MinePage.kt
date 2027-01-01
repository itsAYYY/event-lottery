package io.github.itsayyy.eventlottery.finding

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.parts.Chip
import io.github.itsayyy.eventlottery.parts.ListPage
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.PageSides
import io.github.itsayyy.eventlottery.parts.SectionTitle
import java.time.Instant

/** What Mine can ask for. The screen around it does the rest. */
class MineTaps(
    val onOpen: (eventId: String) -> Unit,
    /** For a result that's still face down. */
    val onTurnCard: (eventId: String) -> Unit,
    val onCreate: () -> Unit,
    val onSeeWhatsOn: () -> Unit,
    val onOnlyWaiting: (Boolean) -> Unit,
    val onTryAgain: () -> Unit,
)

/** The cards someone holds: the draws they're in, the events they run, and what's behind them. */
@Composable
fun MinePage(state: MineState, now: Instant, taps: MineTaps, posterFor: PosterFor) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val grid = gridFor(maxWidth - PageSides * 2)
    val cards = (state.cards as? Live.Here)?.value
    val isOld = (state.cards as? Live.Here)?.isOld == true
    ListPage(stringResource(R.string.tab_mine)) {
        when {
            cards == null -> item(key = "nothing") { NotHereYet(state.cards, stringResource(R.string.mine_cards), taps.onTryAgain) }
            // An empty copy from earlier doesn't say much about what they have now.
            cards.isEmpty && isOld ->
                item(key = "nothing") { NotHereYet(Live.Failed(Problem.NoConnection), stringResource(R.string.mine_cards), taps.onTryAgain) }
            cards.isEmpty -> item(key = "nothing") {
                NothingHere(
                    stringResource(R.string.mine_empty),
                    stringResource(R.string.mine_empty_details),
                    stringResource(R.string.button_whats_on),
                    taps.onSeeWhatsOn,
                )
            }
            else -> {
                if (isOld) item(key = "old") { Notice(stringResource(R.string.mine_old), Modifier.padding(bottom = 16.dp)) }
                if (cards.joined.isNotEmpty() || state.onlyWaiting) {
                    item(key = "filter") { Chip(stringResource(R.string.mine_only_waiting), state.onlyWaiting, taps.onOnlyWaiting) }
                }
                if (state.onlyWaiting) waitingCards(cards, grid, posterFor, taps) else allCards(cards, now, grid, posterFor, taps)
            }
        }
    }
}

private fun LazyListScope.waitingCards(cards: MyCards, grid: CardGrid, posterFor: PosterFor, taps: MineTaps) {
    if (cards.waiting.isNotEmpty()) return joinedCards(cards.waiting, grid, posterFor, taps)
    item(key = "none waiting") {
        NothingHere(
            stringResource(R.string.mine_none_waiting),
            stringResource(R.string.mine_none_waiting_details),
            stringResource(R.string.mine_show_all),
            onButton = { taps.onOnlyWaiting(false) },
        )
    }
}

private fun LazyListScope.allCards(cards: MyCards, now: Instant, grid: CardGrid, posterFor: PosterFor, taps: MineTaps) {
    joinedCards(cards.joined, grid, posterFor, taps)
    item(key = "running") { SectionTitle(stringResource(R.string.mine_running), isFirst = cards.joined.isEmpty()) }
    // The last place in the grid is an empty one, for another event of their own.
    cardRows("running", cards.running + null, grid) { details ->
        if (details == null) {
            CreateCell(grid.cellWidth, taps.onCreate)
        } else {
            EventCell(details.event, grid.cellWidth, foil = null, runningStatus(details, now), posterFor, taps.onOpen)
        }
    }
    if (cards.earlier.isEmpty()) return
    item(key = "earlier") { SectionTitle(stringResource(R.string.mine_earlier)) }
    cardRows("earlier", cards.earlier, grid) { details ->
        val status = CellStatus(stringResource(earlierText(details.standing)))
        val isGone = details.standing == Standing.Removed
        EventCell(details.event, grid.cellWidth, foil = null, status, posterFor, taps.onOpen, isGone)
    }
}

private fun LazyListScope.joinedCards(joined: List<EventDetails>, grid: CardGrid, posterFor: PosterFor, taps: MineTaps) =
    cardRows("joined", joined, grid) { details ->
        val status = CellStatus(joinedText(details.standing), CellStatus.Look.AboutTheDraw)
        if (details.standing == Standing.ResultReady) {
            FaceDownCell(details.event, grid.cellWidth, status, taps.onTurnCard)
        } else {
            EventCell(details.event, grid.cellWidth, details.standing.foil, status, posterFor, taps.onOpen)
        }
    }

/** Null is the place for a new event. An event can be in two sections for a moment, so the [section] is in the keys. */
private fun <T : EventDetails?> LazyListScope.cardRows(section: String, cards: List<T>, grid: CardGrid, cell: @Composable (T) -> Unit) =
    items(cards.chunked(grid.columns), key = { row -> "$section ${row.first()?.event?.id}" }) { row ->
        GridRow { row.forEach { cell(it) } }
    }

@Composable
private fun joinedText(standing: Standing): String = when (standing) {
    Standing.ResultReady -> stringResource(R.string.event_result_ready)
    is Standing.Picked -> stringResource(R.string.mine_answer_by, standing.answerBy.monthDayText().onOneLine())
    Standing.Going -> stringResource(R.string.event_going)
    Standing.NotPicked -> stringResource(R.string.event_still_in)
    else -> stringResource(R.string.event_in_draw)
}

@Composable
private fun runningStatus(details: EventDetails, now: Instant): CellStatus {
    val event = details.event
    val opens = event.registrationOpensAt.toDate().toInstant()
    val closes = event.registrationClosesAt.toDate().toInstant()
    return when {
        event.isTimeToDraw(now) -> CellStatus(stringResource(R.string.mine_time_to_draw), CellStatus.Look.AboutTheDraw)
        (details.standing as? Standing.Organizer)?.role == OrganizerRole.CoOrganizer ->
            CellStatus(stringResource(R.string.whats_on_co_organizer), CellStatus.Look.Bold)
        event.drawnAt != null -> CellStatus(stringResource(R.string.event_spots_taken, numberText(event.takenSpots), spotsText(event.spots)))
        now < opens -> CellStatus(stringResource(R.string.event_soon, opens.shortDayText(now).onOneLine()))
        now < closes -> CellStatus(stringResource(R.string.run_people_waiting, numberText(event.waitingCount)))
        else -> CellStatus(stringResource(R.string.mine_nobody_joined))
    }
}

/** How it ended. Someone who still had a place in the draw when the event was over also hears what became of it. */
private fun earlierText(standing: Standing): Int = when (standing) {
    Standing.Removed -> R.string.mine_removed
    is Standing.GaveUpSpot -> R.string.event_gave_up
    Standing.DidNotAnswer -> R.string.event_late
    Standing.CancelledByOrganizer -> R.string.event_cancelled
    Standing.Going -> R.string.mine_had_a_spot
    Standing.NotPicked -> R.string.mine_not_picked
    is Standing.InDraw -> R.string.mine_never_drawn
    Standing.ResultReady, is Standing.Picked, is Standing.Organizer, is Standing.NotIn -> R.string.mine_over
}
