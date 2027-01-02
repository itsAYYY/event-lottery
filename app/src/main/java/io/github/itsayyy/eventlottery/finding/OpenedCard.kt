package io.github.itsayyy.eventlottery.finding

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import io.github.itsayyy.eventlottery.card.CardFace

// An event's page grows out of the card someone tapped, and shrinks back into it. The list and the page are two
// screens, so this is where one tells the other about the card.

/** The card someone tapped in a list. [details] is what the list knew, so the page doesn't have to start empty. */
@Stable
class OpenedCard(val details: EventDetails, val face: CardFace?, place: Rect) {
    /** Where the card lies in the list, or null while that list isn't on the screen or doesn't have it any more. */
    var place by mutableStateOf<Rect?>(place)

    /** While the event's page has the card, its place in the list is empty. */
    var isAway by mutableStateOf(false)

    private val openedAt = SystemClock.uptimeMillis()

    /** Only right after the tap. Later, [details] can be out of date. */
    val isFresh: Boolean get() = SystemClock.uptimeMillis() - openedAt < 1_000
}

/** The cards that can be opened from the list on the screen, and the one that was. */
@Stable
class OpenableCards {
    private val cards = mutableMapOf<String, ListCard>()

    var opened by mutableStateOf<OpenedCard?>(null)
        private set

    /** Call this right before going to the event's page. */
    fun open(eventId: String) {
        val card = cards[eventId]
        val place = card?.place
        opened = if (place == null) null else OpenedCard(card.details, card.face, place)
    }

    /** The opened card, if it's this event's. */
    fun openedOf(eventId: String): OpenedCard? = opened?.takeIf { it.details.event.id == eventId }

    fun isAway(eventId: String): Boolean = openedOf(eventId)?.isAway == true

    internal fun add(card: ListCard) {
        cards[card.eventId] = card
        hasMoved(card)
    }

    internal fun remove(card: ListCard) {
        if (cards[card.eventId] !== card) return
        cards -= card.eventId
        openedOf(card.eventId)?.place = null
    }

    internal fun hasMoved(card: ListCard) {
        if (cards[card.eventId] === card) openedOf(card.eventId)?.place = card.place
    }
}

val LocalOpenableCards = staticCompositionLocalOf { OpenableCards() }

/** A card in a list, with what it shows and where it is right now. */
internal class ListCard(val eventId: String, var details: EventDetails, var face: CardFace?) {
    var place: Rect? = null
}

/**
 * For a card that the event's page can grow out of. Cards at the side of the hand lean, so they're not [inPlace].
 * Put it on exactly the card, without the words under it.
 */
@Composable
internal fun Modifier.openable(details: EventDetails, face: CardFace?, inPlace: Boolean = true): Modifier {
    val cards = LocalOpenableCards.current
    val eventId = details.event.id
    val card = remember(eventId) { ListCard(eventId, details, face) }
    SideEffect {
        card.details = details
        card.face = face
    }
    DisposableEffect(cards, card, inPlace) {
        if (inPlace) cards.add(card)
        onDispose { cards.remove(card) }
    }
    return this
        .onGloballyPositioned {
            card.place = it.wholeBoundsInRoot()
            cards.hasMoved(card)
        }
        .graphicsLayer { alpha = if (cards.isAway(eventId)) 0f else 1f }
}

/** Also counts the part that's scrolled out of sight. */
internal fun LayoutCoordinates.wholeBoundsInRoot(): Rect = findRootCoordinates().localBoundingBoxOf(this, clipBounds = false)
