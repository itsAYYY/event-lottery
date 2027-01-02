package io.github.itsayyy.eventlottery.finding

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlin.math.max

/** Gives the poster for an event's card. */
typealias PosterFor = @Composable (eventId: String, PosterSharpness) -> Live<CardPicture.Poster?>

/** Small cards next to each other, as many as fit and all as wide. What's on and Mine both use it. */
internal data class CardGrid(val columns: Int, val cellWidth: Dp)

@Composable
internal fun gridFor(width: Dp): CardGrid {
    val fewest = if (LocalDensity.current.fontScale >= LARGE_TEXT) 2 else 3
    val columns = max(fewest, ((width + GRID_GAP) / (SMALLEST_CELL + GRID_GAP)).toInt())
    return CardGrid(columns, (width - GRID_GAP * (columns - 1)) / columns)
}

private const val LARGE_TEXT = 1.3f
private val GRID_GAP = 13.5.dp
private val SMALLEST_CELL = 115.dp

@Composable
internal fun GridRow(modifier: Modifier = Modifier, cells: @Composable RowScope.() -> Unit) =
    Row(modifier.padding(top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(GRID_GAP), content = cells)

/** What's printed on an event's card. Null while its poster is on the way. */
@Composable
internal fun faceOf(event: Event, foil: FoilWord?, sharpness: PosterSharpness, posterFor: PosterFor): CardFace? {
    val poster = if (event.hasPoster) posterFor(event.id, sharpness) else Live.Here(null)
    if (poster == Live.Loading) return null
    // A poster that won't load is no reason to hide the event.
    return (poster as? Live.Here)?.value?.let { CardFace(event.name, event.spots, it, foil) } ?: faceWithoutPoster(event, foil)
}

@Composable
internal fun faceWithoutPoster(event: Event, foil: FoilWord?) =
    CardFace(event.name, event.spots, CardPicture.Spade(event.dayText(), event.timeText(), SpadePosition.forEvent(event.id)), foil)

/** The words with a small card, about where someone stands or how long there is. */
internal data class CellStatus(val text: String, val look: Look = Look.Quiet) {
    enum class Look {
        Quiet,
        Bold,

        /** Burgundy, because it's about the lottery itself. */
        AboutTheDraw,
    }
}

/** An event's small card in the grid, with its name and [status]. [isGone] is for one that was removed. */
@Composable
internal fun EventCell(
    details: EventDetails,
    width: Dp,
    foil: FoilWord?,
    status: CellStatus,
    posterFor: PosterFor,
    onOpen: (eventId: String) -> Unit,
    isGone: Boolean = false,
) {
    val event = details.event
    val face = faceOf(event, foil, PosterSharpness.SmallCard, posterFor)
    val turning = rememberTurning(isReady = face != null)
    Cell(width, stringResource(R.string.whats_on_open), onTap = { onOpen(event.id) }) { cardSize ->
        val place = Modifier.openable(details, face).turnedBy(turning)
        Box(if (isGone) place.grey() else place) {
            if (face != null && turning.showsFront) {
                EventCard(face, cardSize.width)
            } else {
                CardBack(cardSize.width, Modifier.semantics { contentDescription = event.name })
            }
        }
        // The card already says its name to a screen reader.
        CellName(event.name, Modifier.clearAndSetSemantics {})
        StatusLine(status)
    }
}

/** A result that nobody has turned over yet. Tapping it goes straight to turning it. */
@Composable
internal fun FaceDownCell(event: Event, width: Dp, status: CellStatus, onTurn: (eventId: String) -> Unit) =
    Cell(width, stringResource(R.string.button_turn_card), onTap = { onTurn(event.id) }) { cardSize ->
        CardBack(cardSize.width)
        CellName(event.name)
        StatusLine(status)
    }

@Composable
internal fun StatusLine(status: CellStatus, style: TextStyle = MaterialTheme.typography.bodySmall) = Text(
    status.text,
    color = if (status.look == CellStatus.Look.AboutTheDraw) Lottery.colors.burgundyText else Lottery.colors.quietText,
    style = style,
    fontWeight = if (status.look == CellStatus.Look.Quiet) null else FontWeight.Bold,
)

/** The place in the grid for an event of their own. */
@Composable
internal fun CreateCell(width: Dp, onCreate: () -> Unit) = Cell(width, label = null, onCreate) { cardSize ->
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

internal fun Modifier.dashedCard(color: Color, line: Dp, corner: Dp) = drawBehind {
    val thickness = line.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(thickness / 2, thickness / 2),
        size = Size(size.width - thickness, size.height - thickness),
        cornerRadius = CornerRadius(corner.toPx()),
        style = Stroke(thickness, pathEffect = PathEffect.dashPathEffect(floatArrayOf(thickness * 3, thickness * 2))),
    )
}
