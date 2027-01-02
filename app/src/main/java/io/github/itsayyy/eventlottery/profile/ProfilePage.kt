package io.github.itsayyy.eventlottery.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.PageLink
import io.github.itsayyy.eventlottery.organizing.Mistake
import io.github.itsayyy.eventlottery.organizing.SwitchRow
import io.github.itsayyy.eventlottery.organizing.TextInput
import io.github.itsayyy.eventlottery.parts.LinkRow
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.parts.PersonCard
import io.github.itsayyy.eventlottery.parts.SectionTitle
import io.github.itsayyy.eventlottery.parts.emailInSentence
import io.github.itsayyy.eventlottery.theme.Lottery

/** What the page can ask for. The screen around it does the rest. */
class ProfileTaps(
    val onChange: (Details) -> Unit,
    val onLeaveField: (DetailField) -> Unit,
    val onSave: () -> Unit,
    val onTryAgain: () -> Unit,
    val onLogIn: () -> Unit = {},
    val onCreateAccount: () -> Unit = {},
    val onSendAgain: () -> Unit = {},
    val onChangeEmail: () -> Unit = {},
    val onLogOut: () -> Unit = {},
    val onAlerts: (Boolean) -> Unit = {},
    val onHowItWorks: () -> Unit = {},
    val onAdmin: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

/**
 * Someone's own details, their account and the app's settings, under the card that organizers see when names are
 * drawn. [getsAlerts] is whether alerts reach this phone.
 */
@Composable
fun ProfilePage(state: ProfileState, form: ProfileForm, getsAlerts: Boolean, taps: ProfileTaps) {
    val profile = state.profile
    val title = stringResource(R.string.tab_profile)
    if (profile !is Live.Here) {
        Page(title) { NotHereYet(profile, stringResource(R.string.profile_what), taps.onTryAgain) }
        return
    }
    val typed = form.typed ?: state.saved
    Page(title, hero = { PersonCard(typed.name, CARD, isBig = true) }) {
        if (profile.value == null) {
            WhoAreYou()
        } else {
            Text(
                stringResource(R.string.profile_your_card),
                Modifier.fillMaxWidth().padding(bottom = 18.dp),
                color = Lottery.colors.quietText,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        DetailsForm(typed, form, isNew = profile.value == null, hasChanged = typed.asProfile().isUnlike(profile.value), taps)

        SectionTitle(stringResource(R.string.profile_account))
        AccountPart(state.account, taps)

        // It's saved in the profile, so there has to be one. Before that, nobody can send them anything anyway.
        if (profile.value != null) {
            SectionTitle(stringResource(R.string.profile_this_phone))
            SwitchRow(stringResource(R.string.profile_alerts), stringResource(R.string.profile_alerts_details), getsAlerts, taps.onAlerts)
            Line()
        }

        SectionTitle(stringResource(R.string.profile_more))
        LinkRow(stringResource(R.string.event_how_it_works), onClick = taps.onHowItWorks)
        Line()
        if (state.isAdmin) {
            LinkRow(stringResource(R.string.admin_title), stringResource(R.string.admin_details), taps.onAdmin)
            Line()
        }
        LinkRow(stringResource(R.string.delete_title), stringResource(R.string.delete_row), taps.onDelete)
    }
}

/** Only the name, email and phone, for someone who needs a profile before they can go on with something else. */
@Composable
fun AddNamePage(state: ProfileState, form: ProfileForm, onBack: () -> Unit, taps: ProfileTaps) {
    val profile = state.profile
    val title = stringResource(R.string.tab_profile)
    if (profile !is Live.Here) {
        Page(title, onBack) { NotHereYet(profile, stringResource(R.string.profile_what), taps.onTryAgain) }
        return
    }
    val typed = form.typed ?: state.saved
    Page(title, onBack, hero = { PersonCard(typed.name, CARD, isBig = true) }) {
        WhoAreYou()
        DetailsForm(typed, form, isNew = true, hasChanged = true, taps)
    }
}

@Composable
private fun WhoAreYou() {
    SectionTitle(stringResource(R.string.profile_who), isFirst = true)
    Text(stringResource(R.string.profile_who_details), Modifier.padding(bottom = 14.dp), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun DetailsForm(typed: Details, form: ProfileForm, isNew: Boolean, hasChanged: Boolean, taps: ProfileTaps) {
    val focus = remember { DetailField.entries.associateWith { FocusRequester() } }
    LaunchedEffect(form.jumps) {
        if (form.jumps > 0) form.mistakes.minByOrNull { it.field }?.let { focus.getValue(it.field).requestFocus() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        DetailField.entries.forEach { field ->
            TextInput(
                label = stringResource(field.label),
                value = typed[field],
                onChange = { taps.onChange(typed.with(field, it)) },
                onLeave = { taps.onLeaveField(field) },
                example = "",
                modifier = Modifier.focusRequester(focus.getValue(field)).semantics { contentType = field.contentType },
                hint = if (field == DetailField.Phone) stringResource(R.string.field_optional) else null,
                mistake = form.mistakes.firstOrNull { it.field == field }?.let { stringResource(it.text) },
                keyboard = field.keyboard,
                whenDone = if (field == DetailField.entries.last()) KeyboardActions { taps.onSave() } else KeyboardActions.Default,
            )
        }
    }
    val problem = when (form.saving) {
        ProfileSaving.NoConnection -> R.string.profile_offline
        ProfileSaving.SomethingElse -> R.string.problem_else
        else -> null
    }
    Mistake(problem?.let { stringResource(it) })
    val isBusy = form.saving == ProfileSaving.Busy
    PageButton(
        text = stringResource(if (isBusy) R.string.button_saving else if (isNew) R.string.button_save_new else R.string.button_save),
        look = ButtonLook.Blue,
        onClick = taps.onSave,
        modifier = Modifier.padding(top = 18.dp).fillMaxWidth().alpha(if (hasChanged || isBusy) 1f else 0.45f),
        enabled = hasChanged && !isBusy,
    )
}

/** Compares what would be saved, so a space at the end doesn't count as a change. */
private fun Profile.isUnlike(saved: Profile?) =
    saved == null || name != saved.name || email != saved.email || phone != saved.phone

@Composable
private fun AccountPart(account: Account?, taps: ProfileTaps) {
    val type = MaterialTheme.typography
    if (account == null) {
        Text(stringResource(R.string.account_why), Modifier.padding(bottom = 12.dp), style = type.bodyLarge)
        ButtonPair(
            other = { PageButton(stringResource(R.string.account_log_in), ButtonLook.BlueOutline, taps.onLogIn) },
            main = { PageButton(stringResource(R.string.account_create), ButtonLook.Blue, taps.onCreateAccount) },
        )
        return
    }
    if (account.isConfirmed) {
        Text(stringResource(R.string.account_logged_in, emailInSentence(account.email)), Modifier.padding(bottom = 12.dp), style = type.bodyLarge)
    } else {
        Column(
            Modifier
                .padding(bottom = 14.dp)
                .fillMaxWidth()
                .background(Lottery.colors.raised, Lottery.shapes.bigField)
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(stringResource(R.string.check_email), style = type.titleMedium)
            Text(stringResource(R.string.check_email_details, emailInSentence(account.email)), Modifier.padding(top = 4.dp, bottom = 12.dp), style = type.bodyLarge)
            PageButton(stringResource(R.string.confirm_again), ButtonLook.BlueOutline, taps.onSendAgain, Modifier.fillMaxWidth())
            PageLink(stringResource(R.string.wrong_email), taps.onChangeEmail)
        }
    }
    PageButton(stringResource(R.string.log_out), ButtonLook.BlueOutline, taps.onLogOut, Modifier.fillMaxWidth())
}

private val CARD = 110.dp

private val DetailField.label: Int
    get() = when (this) {
        DetailField.Name -> R.string.field_name
        DetailField.Email -> R.string.field_email
        DetailField.Phone -> R.string.field_phone
    }

/** So the phone can offer to fill it in. */
private val DetailField.contentType: ContentType
    get() = when (this) {
        DetailField.Name -> ContentType.PersonFullName
        DetailField.Email -> ContentType.EmailAddress
        DetailField.Phone -> ContentType.PhoneNumber
    }

private val DetailField.keyboard: KeyboardOptions
    get() = when (this) {
        DetailField.Name -> KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next)
        DetailField.Email -> EmailKeyboard
        DetailField.Phone -> KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done)
    }

internal val EmailKeyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)

private val DetailProblem.text: Int
    get() = when (this) {
        DetailProblem.NameMissing -> R.string.mistake_name_missing
        DetailProblem.NameTooLong -> R.string.mistake_name_long
        DetailProblem.EmailInvalid -> R.string.mistake_email
        DetailProblem.PhoneInvalid -> R.string.mistake_phone
    }
