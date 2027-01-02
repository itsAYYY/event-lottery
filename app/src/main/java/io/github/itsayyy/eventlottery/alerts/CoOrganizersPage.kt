package io.github.itsayyy.eventlottery.alerts

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.organizing.firstName
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.ListPage
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.PersonRow
import io.github.itsayyy.eventlottery.parts.SectionTitle

/** What the page for co-organizers can ask for. */
class CoOrganizerTaps(
    val onBack: () -> Unit,
    val onType: (String) -> Unit,
    val onFind: () -> Unit,
    /** Also for asking someone again who said no. */
    val onAsk: (Person) -> Unit,
    /** Asks the owner first. */
    val onTakeOff: (TakingOff) -> Unit,
    val onTryAgain: () -> Unit,
)

/** The owner of an event asks people here to help run it, and sees who does. */
@Composable
fun CoOrganizersPage(state: InviteState, typed: String, taps: CoOrganizerTaps) {
    val live = state.everything
    ListPage(stringResource(R.string.run_co_organizers), taps.onBack) {
        if (live !is Live.Here) {
            item(key = "nothing") { NotHereYet(live, stringResource(R.string.the_event), taps.onTryAgain) }
            return@ListPage
        }
        val everything = live.value
        if (everything == null || everything.me != everything.event.ownerId) {
            item(key = "nothing") {
                NothingHere(stringResource(R.string.co_organizers_not_yours), stringResource(R.string.co_organizers_not_yours_details))
            }
            return@ListPage
        }
        if (live.isOld) item(key = "old") { Notice(stringResource(R.string.people_old), Modifier.padding(bottom = 18.dp)) }
        item(key = "about") {
            Text(stringResource(R.string.co_organizers_about), Modifier.padding(bottom = 18.dp), style = MaterialTheme.typography.bodyLarge)
        }
        if (everything.event.organizerIds.size < MOST_ORGANIZERS) {
            item(key = "finder") {
                PersonFinder(state, typed, taps.onType, taps.onFind, R.string.button_ask_one, taps.onAsk) { it.whyNotAsked }
            }
        } else {
            item(key = "ten") { Notice(stringResource(R.string.co_organizers_ten)) }
        }
        item(key = "list") { SectionTitle(stringResource(R.string.co_organizers_list)) }
        item(key = "owner") { PersonRow(everything.event.ownerName, listOf(stringResource(R.string.co_organizers_you))) }
        items(everything.helpers, key = { it.person.userId }) { helper ->
            Column(Modifier.animateItem()) {
                Line()
                HelperRow(helper, state.busyWith, taps)
            }
        }
    }
}

/** Someone who was asked to help run the event, and what they said. */
private class Helper(val person: Person, val status: InviteStatus)

/** Who helps now, then who hasn't answered, then who said no. Someone who stopped helping isn't here any more. */
private val EventInvites.helpers: List<Helper>
    get() {
        val names = invites.associate { it.userId to it.name }
        val helping = (event.organizerIds - event.ownerId).map { Helper(Person(it, names[it].orEmpty()), InviteStatus.ACCEPTED) }
        val asked = invites
            .filter { it.kind == InviteKind.CO_ORGANIZER && it.userId !in event.organizerIds && it.status != InviteStatus.ACCEPTED }
            .map { Helper(Person(it.userId, it.name), it.status) }
        return helping + asked.sortedBy { it.status == InviteStatus.DECLINED }
    }

@Composable
private fun HelperRow(helper: Helper, busyWith: String?, taps: CoOrganizerTaps) {
    val person = helper.person
    val (words, button, onClick) = when (helper.status) {
        InviteStatus.ACCEPTED -> Triple(R.string.co_organizer, R.string.button_remove) { taps.onTakeOff(TakingOff(person, wasAsked = false)) }
        InviteStatus.PENDING -> Triple(R.string.invite_waiting, R.string.button_take_back) { taps.onTakeOff(TakingOff(person, wasAsked = true)) }
        InviteStatus.DECLINED -> Triple(R.string.invite_no, R.string.button_ask_again) { taps.onAsk(person) }
    }
    PersonRow(
        person.name.ifBlank { stringResource(R.string.people_no_name) },
        listOf(stringResource(words)),
        cardName = person.name,
        end = {
            PersonButton(button, ButtonLook.BlueOutline, isWorking = busyWith == person.userId, isBusy = busyWith != null, onClick = onClick)
        },
    )
}

@Composable
internal fun TakingOff.words(): Ask {
    val someone = stringResource(R.string.people_someone)
    return Ask(
        title = if (wasAsked) {
            stringResource(R.string.co_organizer_take_back_title, firstName(person.name).ifEmpty { someone })
        } else {
            stringResource(R.string.co_organizer_remove_title, person.name.ifBlank { someone })
        },
        details = stringResource(if (wasAsked) R.string.co_organizer_take_back_details else R.string.co_organizer_remove_details),
        yes = stringResource(if (wasAsked) R.string.co_organizer_take_back_yes else R.string.button_remove),
        no = stringResource(R.string.button_go_back),
        look = ButtonLook.Dark,
    )
}

@get:StringRes
internal val InviteResult.whyNotAsked: Int
    get() = when (this) {
        InviteResult.AlreadyInvited -> R.string.co_organizer_already_asked
        InviteResult.AlreadyOrganizer -> R.string.co_organizer_already
        InviteResult.TooManyOrganizers -> R.string.co_organizers_ten
        InviteResult.NoEvent -> R.string.invite_event_gone
        InviteResult.NotAllowed -> R.string.co_organizer_not_owner
        InviteResult.NoConnection -> R.string.invite_offline
        // The last four can't happen here: the draw and the dates don't matter for helping, and a yes isn't a problem.
        InviteResult.SomethingElse,
        InviteResult.AlreadyInDraw,
        InviteResult.Closed,
        InviteResult.NotPrivate,
        InviteResult.Invited,
        -> R.string.problem_else
    }
