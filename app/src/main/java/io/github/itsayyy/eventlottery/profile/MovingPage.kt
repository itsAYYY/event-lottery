package io.github.itsayyy.eventlottery.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.parts.EventRow
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.parts.PersonRow
import io.github.itsayyy.eventlottery.parts.SectionTitle
import io.github.itsayyy.eventlottery.parts.faceOf
import io.github.itsayyy.eventlottery.theme.Lottery

/**
 * What this phone did without an account, before it moves to the one someone logs in to. It says whose phone it
 * is, because they may have borrowed it.
 */
@Composable
fun MovingPage(moving: Moving, form: AccountForm, onMove: () -> Unit, onNotMine: () -> Unit) = Page(
    title = stringResource(R.string.moving_title),
    onBack = onNotMine,
    foot = {
        ButtonPair(
            other = { PageButton(stringResource(R.string.moving_not_mine), ButtonLook.BlueOutline, onNotMine, enabled = !form.isBusy) },
            main = {
                PageButton(stringResource(if (form.isBusy) R.string.moving_now else R.string.moving_yes), ButtonLook.Blue, onMove, enabled = !form.isBusy)
            },
        )
    },
) {
    val note = when {
        form.problem == AccountResult.Problem.NoConnection -> R.string.moving_dropped
        form.problem != null -> R.string.problem_else
        form.hasChanged -> R.string.moving_changed
        else -> null
    }
    if (note != null) Notice(stringResource(note), Modifier.padding(bottom = 18.dp))
    val type = MaterialTheme.typography
    Text(stringResource(R.string.moving_details), style = type.bodyLarge)
    if (moving.name != null) {
        PersonRow(moving.name, listOf(stringResource(R.string.moving_whose)))
        Line()
    }

    SectionTitle(stringResource(R.string.moving_what))
    BigNumbers(moving)
    val also = moving.smallThings()
    Text(
        listOfNotNull(also?.let { stringResource(R.string.moving_also, it) }, stringResource(R.string.moving_keeps)).joinToString(" "),
        Modifier.padding(top = 10.dp),
        color = Lottery.colors.quietText,
        style = type.bodyLarge,
    )

    if (moving.lostSpots.isNotEmpty()) {
        SectionTitle(stringResource(R.string.moving_lost))
        moving.lostSpots.forEachIndexed { index, spot ->
            if (index > 0) Line()
            EventRow(faceOf(spot.event, foil = spot.why.foil)) {
                Text(spot.eventName, style = type.titleMedium)
                Text(stringResource(spot.why.text), color = Lottery.colors.quietText, style = type.bodyLarge)
            }
        }
    }
}

/** What matters most, in big numbers. Things there are none of aren't worth a zero. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BigNumbers(moving: Moving) {
    val numbers = listOf(
        R.plurals.moving_draws to moving.draws,
        R.plurals.moving_spots to moving.spots,
        R.plurals.moving_events to moving.events,
        R.plurals.moving_comments to moving.comments,
    ).filter { (_, count) -> count > 0 }
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(8.dp)) {
        numbers.forEach { (words, count) ->
            Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(numberText(count), style = MaterialTheme.typography.headlineLarge)
                Text(
                    pluralStringResource(words, count),
                    color = Lottery.colors.quietText,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Like "2 invites, 6 alerts and an unfinished event". Null when there's nothing like that. */
@Composable
private fun Moving.smallThings(): String? {
    val things = listOf(
        R.plurals.moving_invites to invites,
        R.plurals.moving_alerts to alerts,
        R.plurals.moving_already_in to alreadyIn,
        R.plurals.moving_earlier to earlier,
    ).filter { (_, count) -> count > 0 }.map { (words, count) -> pluralStringResource(words, count, numberText(count)) } +
        listOfNotNull(if (hasDraft) stringResource(R.string.moving_draft) else null)
    return when (things.size) {
        0 -> null
        1 -> things.single()
        else -> stringResource(R.string.and_two, things.dropLast(1).joinToString(), things.last())
    }
}

private val LostSpot.Why.foil: FoilWord?
    get() = when (this) {
        LostSpot.Why.NotAnswered -> FoilWord.Picked
        LostSpot.Why.AlreadyGoing -> FoilWord.Going
        LostSpot.Why.OrganizesIt -> null
    }

private val LostSpot.Why.text: Int
    get() = when (this) {
        LostSpot.Why.NotAnswered -> R.string.lost_not_answered
        LostSpot.Why.AlreadyGoing -> R.string.lost_already_going
        LostSpot.Why.OrganizesIt -> R.string.lost_organizes
    }
