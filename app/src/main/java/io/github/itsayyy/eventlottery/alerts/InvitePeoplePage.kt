package io.github.itsayyy.eventlottery.alerts

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.parts.LinkRow
import io.github.itsayyy.eventlottery.parts.ListPage
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.PersonRow
import io.github.itsayyy.eventlottery.parts.SectionTitle
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant

/** What the page for inviting people can ask for. */
class InviteTaps(
    val onBack: () -> Unit,
    val onType: (String) -> Unit,
    val onFind: () -> Unit,
    /** Also for asking someone again who said no. */
    val onInvite: (Person) -> Unit,
    val onShowCode: () -> Unit,
    val onTryAgain: () -> Unit,
)

/** Organizers of a private event invite people here, and see what everyone said. */
@Composable
fun InvitePeoplePage(state: InviteState, typed: String, now: Instant, taps: InviteTaps) {
    val live = state.everything
    ListPage(stringResource(R.string.button_invite), taps.onBack) {
        if (live !is Live.Here) {
            item(key = "nothing") { NotHereYet(live, stringResource(R.string.the_event), taps.onTryAgain) }
            return@ListPage
        }
        val everything = live.value
        if (everything == null) {
            item(key = "nothing") { NothingHere(stringResource(R.string.edit_not_yours), stringResource(R.string.edit_not_yours_details)) }
            return@ListPage
        }
        if (!everything.event.inviteOnly) {
            item(key = "nothing") {
                NothingHere(
                    stringResource(R.string.invite_public),
                    stringResource(R.string.invite_public_details),
                    stringResource(R.string.run_code),
                    taps.onShowCode,
                )
            }
            return@ListPage
        }
        val isOpen = everything.event.registrationAt(now) != Registration.Closed
        if (live.isOld) item(key = "old") { Notice(stringResource(R.string.people_old), Modifier.padding(bottom = 18.dp)) }
        if (isOpen) {
            item(key = "finder") {
                PersonFinder(state, typed, taps.onType, taps.onFind, R.string.button_invite_one, taps.onInvite) { it.whyNotInvited }
            }
            item(key = "code") {
                Column(Modifier.padding(top = 10.dp)) {
                    LinkRow(stringResource(R.string.invite_code), stringResource(R.string.invite_code_details), taps.onShowCode)
                }
            }
        } else {
            item(key = "closed") { Notice(stringResource(R.string.invite_closed)) }
        }
        invited(everything.invited, state.busyWith, canAskAgain = isOpen, taps.onInvite)
    }
}

/** Not the ones who were asked to help, because those are on the page for co-organizers. */
private val EventInvites.invited get() = invites.filter { it.kind == InviteKind.WAITING_LIST && it.userId !in event.organizerIds }

private fun LazyListScope.invited(invites: List<Invite>, busyWith: String?, canAskAgain: Boolean, onInvite: (Person) -> Unit) {
    item(key = "invited") { SectionTitle(stringResource(R.string.invite_list)) }
    if (invites.isEmpty()) {
        item(key = "nobody") {
            Text(stringResource(R.string.invite_list_none), color = Lottery.colors.quietText, style = MaterialTheme.typography.bodyLarge)
        }
    }
    itemsIndexed(invites, key = { _, invite -> invite.userId }) { place, invite ->
        Column(Modifier.animateItem()) {
            if (place > 0) Line()
            // Nobody can be invited without a name. Someone who scanned the code can only scan it again.
            val isAskable = canAskAgain && invite.status == InviteStatus.DECLINED && invite.name.isNotBlank()
            PersonRow(
                invite.name.ifBlank { stringResource(R.string.invite_scanned) },
                listOf(stringResource(invite.status.words)),
                cardName = invite.name,
                end = if (isAskable) {
                    {
                        PersonButton(R.string.button_ask_again, ButtonLook.BlueOutline, isWorking = busyWith == invite.userId, isBusy = busyWith != null) {
                            onInvite(Person(invite.userId, invite.name))
                        }
                    }
                } else {
                    null
                },
            )
        }
    }
}

@get:StringRes
internal val InviteStatus.words: Int
    get() = when (this) {
        InviteStatus.PENDING -> R.string.invite_waiting
        InviteStatus.ACCEPTED -> R.string.invite_yes
        InviteStatus.DECLINED -> R.string.invite_no
    }

@get:StringRes
internal val InviteResult.whyNotInvited: Int
    get() = when (this) {
        InviteResult.AlreadyInvited -> R.string.invite_already
        InviteResult.AlreadyInDraw -> R.string.invite_in_draw
        InviteResult.AlreadyOrganizer -> R.string.invite_organizer
        InviteResult.Closed -> R.string.invite_closed
        InviteResult.NotPrivate -> R.string.invite_not_private
        InviteResult.NoEvent -> R.string.invite_event_gone
        InviteResult.NotAllowed -> R.string.invite_not_yours
        InviteResult.NoConnection -> R.string.invite_offline
        // The last two can't happen here: only co-organizers are counted, and a yes isn't a problem.
        InviteResult.SomethingElse, InviteResult.TooManyOrganizers, InviteResult.Invited -> R.string.problem_else
    }
