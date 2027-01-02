package io.github.itsayyy.eventlottery.finding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.LinkRow
import io.github.itsayyy.eventlottery.parts.SectionTitle

/** Everything an organizer can go and do from their event's page. */
enum class RunTap {
    /** Only for public events, because a private event's code soon stops working. */
    ShareCode,
    SeePeople,
    SendMessage,
    InvitePeople,
    SeeMap,
    CoOrganizers,
    HandOver,
    TakeDown,
    StopHelping,
}

/** What the organizers of an event can do with it. Who else helps and what happens to it is up to the owner. */
@Composable
internal fun RunThisEvent(event: Event, organizer: Standing.Organizer, onShowCode: () -> Unit, onTap: (RunTap) -> Unit) {
    Spacer(Modifier.height(10.dp))
    Line()
    Column(Modifier.padding(top = 20.dp)) {
        SectionTitle(stringResource(R.string.run_title), isFirst = true)
        val codeDetails = if (event.inviteOnly) R.string.run_code_private else R.string.run_code_public
        LinkRow(stringResource(R.string.run_code), stringResource(codeDetails), onShowCode)
        LinkRow(stringResource(R.string.run_people), stringResource(R.string.run_people_waiting, numberText(event.waitingCount))) { onTap(RunTap.SeePeople) }
        LinkRow(stringResource(R.string.run_message)) { onTap(RunTap.SendMessage) }
        if (event.inviteOnly) LinkRow(stringResource(R.string.button_invite)) { onTap(RunTap.InvitePeople) }
        if (event.needsLocation) LinkRow(stringResource(R.string.run_map)) { onTap(RunTap.SeeMap) }
        if (organizer.role == OrganizerRole.Owner) {
            val helpers = event.organizerIds.size - 1
            LinkRow(stringResource(R.string.run_co_organizers), numberText(helpers).takeIf { helpers > 0 }) { onTap(RunTap.CoOrganizers) }
            LinkRow(stringResource(R.string.run_hand_over), stringResource(R.string.run_hand_over_details)) { onTap(RunTap.HandOver) }
        }
        if (organizer.canTakeDown) {
            LinkRow(stringResource(R.string.run_take_down), stringResource(R.string.run_take_down_details)) { onTap(RunTap.TakeDown) }
        } else {
            LinkRow(stringResource(R.string.run_stop)) { onTap(RunTap.StopHelping) }
        }
    }
}

@Composable
internal fun stopHelpingQuestion() = Ask(
    title = stringResource(R.string.run_stop_title),
    details = stringResource(R.string.run_stop_details),
    yes = stringResource(R.string.run_stop_yes),
    no = stringResource(R.string.run_stop_no),
    look = ButtonLook.Dark,
)
