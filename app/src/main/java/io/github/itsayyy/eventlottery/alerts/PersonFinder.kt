package io.github.itsayyy.eventlottery.alerts

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.organizing.TextInput
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.PersonRow
import io.github.itsayyy.eventlottery.theme.Lottery

/**
 * A box to type someone's whole name, email or phone, and whoever that is. [button] is what happens to them, like
 * "Invite", and [reasons] says why it didn't work.
 */
@Composable
internal fun PersonFinder(
    state: InviteState,
    typed: String,
    onType: (String) -> Unit,
    onFind: () -> Unit,
    @StringRes button: Int,
    onInvite: (Person) -> Unit,
    reasons: (InviteResult) -> Int,
) {
    val focus = LocalFocusManager.current
    val find = {
        // Without the keyboard there's room for whoever is found.
        focus.clearFocus()
        onFind()
    }
    Column(Modifier.fillMaxWidth()) {
        TextInput(
            label = stringResource(R.string.invite_who),
            value = typed,
            onChange = onType,
            onLeave = {},
            example = "",
            mistake = if (state.search == SearchOutcome.NothingTyped) stringResource(R.string.invite_nothing_typed) else null,
            keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Search),
            whenDone = KeyboardActions(onSearch = { find() }),
        )
        Text(
            stringResource(R.string.invite_who_details),
            Modifier.padding(top = 6.dp),
            color = Lottery.colors.quietText,
            style = MaterialTheme.typography.bodySmall,
        )
        PageButton(
            stringResource(if (state.isLooking) R.string.invite_finding else R.string.invite_find),
            ButtonLook.Blue,
            onClick = find,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            enabled = !state.isLooking,
        )
        when (val search = state.search) {
            null, SearchOutcome.NothingTyped -> Unit
            is SearchOutcome.OnePerson -> FoundPerson(search, state.busyWith, button, onInvite, reasons)
            SearchOutcome.Nobody -> SearchNotice(R.string.invite_nobody)
            is SearchOutcome.SeveralPeople -> SearchNotice(
                when (search.typed) {
                    TypedContact.Name -> R.string.invite_same_name
                    TypedContact.Email -> R.string.invite_same_email
                    TypedContact.Phone -> R.string.invite_same_phone
                },
            )
            is SearchOutcome.Failed -> SearchNotice(if (search.why == Problem.NoConnection) R.string.invite_offline else R.string.problem_else)
        }
    }
}

@Composable
private fun SearchNotice(@StringRes text: Int) = Notice(stringResource(text), Modifier.padding(top = 14.dp))

@Composable
private fun FoundPerson(found: SearchOutcome.OnePerson, busyWith: String?, @StringRes button: Int, onInvite: (Person) -> Unit, reasons: (InviteResult) -> Int) {
    // The button stays when trying again can help.
    val canTry = found.whyNot == null || found.whyNot == InviteResult.NoConnection || found.whyNot == InviteResult.SomethingElse
    PersonRow(
        found.person.name,
        listOfNotNull(found.whyNot?.let { stringResource(reasons(it)) }),
        modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        end = if (canTry) {
            { PersonButton(button, ButtonLook.Blue, isWorking = busyWith == found.person.userId, isBusy = busyWith != null) { onInvite(found.person) } }
        } else {
            null
        },
    )
}

/** The button next to someone in a list. Only one person's works at a time. */
@Composable
internal fun PersonButton(@StringRes text: Int, look: ButtonLook, isWorking: Boolean, isBusy: Boolean, onClick: () -> Unit) =
    PageButton(stringResource(if (isWorking) R.string.button_working else text), look, onClick, enabled = !isBusy)
