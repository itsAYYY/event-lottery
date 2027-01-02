package io.github.itsayyy.eventlottery.finding

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.draw.ResultCard
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.parts.PersonCard
import io.github.itsayyy.eventlottery.theme.Lottery

/** [event] is the one it was opened from. [chances] is null for its organizers, and when there's no draw coming. */
data class HowItWorksState(val event: Event? = null, val chances: Chances? = null)

/** The lottery in six steps, each with its own small cards. */
@Composable
fun HowItWorksPage(state: HowItWorksState, onBack: () -> Unit) = Page(stringResource(R.string.event_how_it_works), onBack) {
    val event = state.event
    if (event != null && state.chances != null) TheirChances(event, state.chances)

    // Never the event's own card. With "GOING" on it, someone could think that they got a spot.
    val example = CardFace(
        stringResource(R.string.how_example),
        spots = 20,
        CardPicture.Spade(stringResource(R.string.how_example_day), stringResource(R.string.how_example_time), SpadePosition.forEvent("")),
        foil = null,
    )

    Step(R.string.how_join, stringResource(R.string.how_join_details), { EventCard(example.copy(foil = FoilWord.InDraw), it) })
    Step(R.string.how_closes, stringResource(R.string.how_closes_details), { CardBack(it) }, { CardBack(it) }, { CardBack(it) })
    Step(
        R.string.how_drawn,
        stringResource(R.string.how_drawn_details),
        { PersonCard("Mei Tran", it, isBig = true) },
        { PersonCard("Omar Diaz", it, isBig = true) },
        { PersonCard("Lena Fox", it, isBig = true) },
    )
    Step(
        R.string.how_turn,
        stringResource(R.string.how_turn_details),
        { ResultCard(hasSpot = false, example.name, it) },
        { ResultCard(hasSpot = true, example.name, it) },
    )
    Step(
        R.string.how_answer,
        if (event == null) {
            stringResource(R.string.how_answer_details)
        } else {
            stringResource(R.string.how_answer_details_days, pluralStringResource(R.plurals.days, event.answerDays, numberText(event.answerDays)))
        },
        { EventCard(example.copy(foil = FoilWord.Going), it) },
    )
    Step(R.string.how_again, stringResource(R.string.how_again_details), { CardBack(it) }, isLast = true)
}

@Composable
private fun TheirChances(event: Event, chances: Chances) {
    val waiting = stringResource(R.string.event_waiting_for, numberText(event.waitingCount), spotsText(event.spots))
    Column(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).background(Lottery.colors.raised, Lottery.shapes.button).padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(4.dp),
    ) {
        Text(event.name, style = MaterialTheme.typography.titleMedium)
        Text(
            if (chances.isEveryone) {
                stringResource(R.string.how_chances_everyone, waiting)
            } else {
                stringResource(R.string.how_chances, waiting, stringResource(R.string.how_one_in, numberText(chances.picked), numberText(chances.outOf)).onOneLine())
            },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** One to three [cards], which get the width they should have, next to what happens. With large text they go above it. */
@Composable
private fun Step(@StringRes title: Int, details: String, vararg cards: @Composable (Dp) -> Unit, isLast: Boolean = false) {
    val words = @Composable {
        Column {
            Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(details, Modifier.padding(top = 4.dp), color = Lottery.colors.quietText, style = MaterialTheme.typography.bodyLarge)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
        // On a narrow phone the words need the room more than the cards do.
        val card = if (maxWidth < 300.dp) 56.dp else 74.dp
        if (LocalDensity.current.fontScale >= LARGE_TEXT) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Cards(74.dp, cards.toList())
                words()
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Cards(card, cards.toList())
                words()
            }
        }
    }
    if (!isLast) Line()
}

/** Held like a few cards in a hand. The words next to them say everything they do. */
@Composable
private fun Cards(width: Dp, cards: List<@Composable (Dp) -> Unit>) {
    Box(Modifier.size(width * 1.78f, width * 1.55f).clearAndSetSemantics {}, Alignment.Center) {
        cards.forEachIndexed { index, card ->
            // From -1 on the left to 1 on the right.
            val side = if (cards.size == 1) 0f else 2f * index / (cards.size - 1) - 1
            val isPair = cards.size == 2
            Box(
                Modifier.graphicsLayer {
                    translationX = (width * (if (isPair) 0.3f else 0.35f) * side).toPx()
                    rotationZ = (if (isPair) 8f else 12f) * side
                },
            ) { card(width) }
        }
    }
}

private const val LARGE_TEXT = 1.3f
