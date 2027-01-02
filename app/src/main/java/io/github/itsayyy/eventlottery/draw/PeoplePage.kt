package io.github.itsayyy.eventlottery.draw

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.answerDeadline
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.PageLink
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.finding.text
import io.github.itsayyy.eventlottery.finding.timeLeft
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.AskSheet
import io.github.itsayyy.eventlottery.parts.ListPage
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.PersonRow
import io.github.itsayyy.eventlottery.parts.breakableEmail
import io.github.itsayyy.eventlottery.theme.Lottery

/** What the lists of people can ask for. The screen around them does the rest. */
internal class PeopleTaps(
    val onBack: () -> Unit,
    /** To the people in the list that's open. */
    val onMessage: (PeopleTab) -> Unit,
    val onMap: () -> Unit,
    val onDraw: () -> Unit,
    val onTakeBack: (Entry) -> Unit,
    val onSaveFile: () -> Unit,
    val onTryAgain: () -> Unit,
)

/** Everyone who joined an event, in four lists. They change by themselves. */
@Composable
internal fun PeoplePage(state: PeopleState, taps: PeopleTaps) {
    val live = state.everything
    val everything = (live as? Live.Here)?.value
    val isOld = (live as? Live.Here)?.isOld == true
    var chosenTab by rememberSaveable { mutableStateOf<PeopleTab?>(null) }
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    // Someone who moves to another list while they're looking shouldn't change which one they see.
    val firstTab = rememberSaveable(everything != null) { everything?.firstTab() ?: PeopleTab.Waiting }
    val tab = chosenTab ?: firstTab
    val isTextLarge = LocalDensity.current.fontScale >= LARGE_TEXT
    val hasMap = everything?.event?.needsLocation == true

    ListPage(
        stringResource(R.string.people_title),
        taps.onBack,
        action = {
            if (everything != null && !isTextLarge) {
                TopLink(stringResource(R.string.draw_message), onClick = { taps.onMessage(tab) })
                if (hasMap) TopLink(stringResource(R.string.draw_map), taps.onMap)
            }
        },
        foot = everything?.takeUnless { isOld }?.let { footOf(it, tab, taps) },
    ) {
        if (everything != null && isTextLarge) {
            // Next to the title there's no room for them.
            item(key = "links") {
                Row {
                    PageLink(stringResource(R.string.draw_message), onClick = { taps.onMessage(tab) })
                    Spacer(Modifier.width(24.dp))
                    if (hasMap) PageLink(stringResource(R.string.draw_map), taps.onMap)
                }
            }
        }
        item(key = "tabs") { PeopleTabs(everything?.people, tab, onSelect = { chosenTab = it }, Modifier.padding(bottom = 8.dp)) }
        if (everything == null) {
            val problem = if (live is Live.Here) Live.Failed(Problem.SomethingElse) else live
            item(key = "nothing") { NotHereYet(problem, stringResource(R.string.people_list), taps.onTryAgain) }
        } else {
            if (isOld) item(key = "old") { Notice(stringResource(R.string.people_old), Modifier.padding(top = 8.dp)) }
            peopleRows(everything, tab, state.takingBack, canChange = !isOld, onTakeBack = { asking = it.userId })
        }
    }

    val asked = everything?.people?.selected?.find { it.userId == asking }
    if (asked != null) {
        TakeBackSheet(asked, onClose = { asking = null }, onYes = {
            asking = null
            taps.onTakeBack(asked)
        })
    }
}

/** The list that matters most right now: who still has to answer, then who's going. */
private fun EventWithPeople.firstTab(): PeopleTab = when {
    people.selected.isNotEmpty() -> PeopleTab.Selected
    people.enrolled.isNotEmpty() -> PeopleTab.Enrolled
    else -> PeopleTab.Waiting
}

private fun LazyListScope.peopleRows(
    everything: EventWithPeople,
    tab: PeopleTab,
    takingBack: TakingBack?,
    canChange: Boolean,
    onTakeBack: (Entry) -> Unit,
) {
    val shown = everything.people.on(tab)
    if (shown.isEmpty()) {
        item(key = "nobody $tab") { NobodyIn(tab, everything.isFirstDraw) }
        return
    }
    item(key = "about $tab") { About(everything, tab) }
    items(shown, key = { it.userId }) { entry ->
        Column(Modifier.animateItem()) {
            PersonRow(
                nameOf(entry),
                listOf(breakableEmail(entry.email)).filter(String::isNotBlank),
                important = everything.newsAbout(entry, tab),
                cardName = entry.name,
                end = if (tab == PeopleTab.Selected && canChange) {
                    { TakeBackButton(entry, takingBack, onTakeBack) }
                } else {
                    null
                },
            )
            Line()
        }
    }
}

@Composable
private fun TakeBackButton(entry: Entry, takingBack: TakingBack?, onTakeBack: (Entry) -> Unit) {
    val isBusy = takingBack != null && takingBack.result == null
    PageButton(
        stringResource(if (isBusy && takingBack.entry.userId == entry.userId) R.string.button_working else R.string.people_take_back),
        ButtonLook.BlueOutline,
        onClick = { onTakeBack(entry) },
        enabled = !isBusy,
    )
}

/** How long they have left, or why they aren't going. */
@Composable
private fun EventWithPeople.newsAbout(entry: Entry, tab: PeopleTab): String? = when (tab) {
    PeopleTab.Waiting, PeopleTab.Enrolled -> null
    PeopleTab.Selected -> {
        val deadline = event.answerDeadline(entry)
        when {
            deadline == null -> null
            event.isTooLate(entry, now) -> stringResource(R.string.people_no_time_left)
            else -> stringResource(R.string.people_time_left, timeLeft(now, deadline).text())
        }
    }
    PeopleTab.Cancelled -> when (entry.cancelledBy) {
        CancelledBy.ENTRANT -> stringResource(R.string.people_gave_up)
        CancelledBy.NO_ANSWER -> stringResource(R.string.people_no_answer)
        CancelledBy.ORGANIZER -> stringResource(R.string.people_taken_back)
        null -> null
    }
}

/** What an organizer should know about a list before reading it. */
@Composable
private fun About(everything: EventWithPeople, tab: PeopleTab) {
    val free = everything.freeSpots
    val waiting = everything.people.waiting.size
    val text = when {
        tab == PeopleTab.Selected -> stringResource(R.string.people_selected_details)
        tab != PeopleTab.Cancelled || free <= 0 -> return
        waiting == 0 -> pluralStringResource(R.plurals.people_free_nobody, free, numberText(free))
        else -> pluralStringResource(
            R.plurals.people_free_again,
            free,
            numberText(free),
            pluralStringResource(R.plurals.people_count, waiting, numberText(waiting)),
        )
    }
    Text(text, Modifier.padding(top = 10.dp, bottom = 6.dp), color = Lottery.colors.quietText, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun NobodyIn(tab: PeopleTab, isFirstDraw: Boolean) = when (tab) {
    PeopleTab.Waiting ->
        if (isFirstDraw) {
            NothingHere(stringResource(R.string.people_nobody_yet), stringResource(R.string.people_none_joined))
        } else {
            NothingHere(stringResource(R.string.people_nobody_here), stringResource(R.string.people_none_waiting))
        }
    PeopleTab.Selected -> NothingHere(stringResource(R.string.people_nobody_yet), stringResource(R.string.people_none_selected))
    PeopleTab.Enrolled -> NothingHere(stringResource(R.string.people_nobody_yet), stringResource(R.string.people_none_enrolled))
    PeopleTab.Cancelled -> NothingHere(stringResource(R.string.people_nobody_here), stringResource(R.string.people_none_cancelled))
}

/** The one thing that makes sense to do with this list, or null when there's nothing to do. */
private fun footOf(everything: EventWithPeople, tab: PeopleTab, taps: PeopleTaps): (@Composable () -> Unit)? {
    val canDraw = everything.moment == DrawMoment.Ready
    return when (tab) {
        PeopleTab.Waiting -> when {
            canDraw -> {
                { PageButton(drawText(everything), ButtonLook.Burgundy, taps.onDraw) }
            }
            everything.moment == DrawMoment.TooEarly -> {
                { Text(tooEarlyText(everything), style = MaterialTheme.typography.titleMedium) }
            }
            else -> null
        }
        PeopleTab.Selected -> null
        PeopleTab.Enrolled -> if (everything.people.enrolled.isEmpty()) {
            null
        } else {
            { PageButton(stringResource(R.string.people_save), ButtonLook.BlueOutline, taps.onSaveFile) }
        }
        PeopleTab.Cancelled -> if (canDraw && everything.people.cancelled.isNotEmpty()) {
            { PageButton(drawText(everything), ButtonLook.Burgundy, taps.onDraw) }
        } else {
            null
        }
    }
}

@Composable
private fun TakeBackSheet(entry: Entry, onYes: () -> Unit, onClose: () -> Unit) {
    val someone = stringResource(R.string.people_someone)
    AskSheet(
        Ask(
            title = stringResource(R.string.people_take_back_title, entry.firstName(someone)),
            details = stringResource(R.string.people_take_back_details, entry.name.ifBlank { someone }.replaceFirstChar(Char::uppercase)),
            yes = stringResource(R.string.people_take_back_yes),
            no = stringResource(R.string.people_take_back_no),
            look = ButtonLook.Dark,
        ),
        onYes,
        onClose,
    )
}

internal fun Entry.firstName(ifNone: String): String = name.trim().substringBefore(' ').ifEmpty { ifNone }
