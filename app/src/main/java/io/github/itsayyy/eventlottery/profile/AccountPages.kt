package io.github.itsayyy.eventlottery.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.PageLink
import io.github.itsayyy.eventlottery.organizing.TextInput
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.parts.emailInSentence
import io.github.itsayyy.eventlottery.theme.Lottery

/** What the account pages can ask for. Each page only uses some of them. */
class AccountTaps(
    val onBack: () -> Unit,
    val onEmail: (String) -> Unit = {},
    val onPassword: (String) -> Unit = {},
    val onPasswordAgain: (String) -> Unit = {},
    /** The main button. */
    val onGo: () -> Unit = {},
    val onGoogle: () -> Unit = {},
    val onLogInInstead: () -> Unit = {},
    val onForgotPassword: () -> Unit = {},
    val onSendAgain: () -> Unit = {},
)

@Composable
fun CreateAccountPage(form: AccountForm, taps: AccountTaps) = Page(stringResource(R.string.account_create), taps.onBack) {
    Text(stringResource(R.string.create_account_keeps), Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.bodyLarge)
    EmailInput(R.string.field_email, form, taps)
    if (form.problem == AccountResult.Problem.EmailTaken) {
        PageButton(stringResource(R.string.log_in_instead), ButtonLook.BlueOutline, taps.onLogInInstead, Modifier.padding(top = 10.dp).fillMaxWidth())
    }
    Spacer(Modifier.height(16.dp))
    val weak = form.problem == AccountResult.Problem.PasswordTooWeak
    PasswordInput(
        R.string.field_password,
        form.password,
        taps.onPassword,
        mistake = when {
            AccountMistake.PasswordShort in form.mistakes -> R.string.mistake_password_short
            weak -> R.string.mistake_password_weak
            else -> null
        },
        isNew = true,
    )
    Spacer(Modifier.height(16.dp))
    PasswordInput(
        R.string.field_password_again,
        form.passwordAgain,
        taps.onPasswordAgain,
        mistake = R.string.mistake_passwords_differ.takeIf { AccountMistake.PasswordsDiffer in form.mistakes },
        isNew = true,
        whenDone = taps.onGo,
    )
    WhatWentWrong(form.problem)
    GoButton(if (form.isBusy) R.string.creating_account else R.string.account_create, form, taps)
    OrGoogle(form, taps)
}

@Composable
fun LogInPage(form: AccountForm, taps: AccountTaps) = Page(stringResource(R.string.account_log_in), taps.onBack) {
    EmailInput(R.string.field_email, form, taps)
    Spacer(Modifier.height(16.dp))
    PasswordInput(
        R.string.field_password,
        form.password,
        taps.onPassword,
        mistake = when {
            AccountMistake.PasswordMissing in form.mistakes -> R.string.mistake_password_missing
            form.problem == AccountResult.Problem.WrongEmailOrPassword -> R.string.mistake_log_in
            else -> null
        },
        whenDone = taps.onGo,
    )
    PageLink(stringResource(R.string.forgot_password), taps.onForgotPassword)
    if (form.problem == AccountResult.Problem.EmailNotConfirmed) {
        Column(
            Modifier.padding(top = 8.dp).fillMaxWidth().background(Lottery.colors.raised, Lottery.shapes.bigField).padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Text(stringResource(R.string.confirm_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.confirm_to_log_in, emailInSentence(form.email.trim())),
                Modifier.padding(top = 4.dp, bottom = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            PageButton(stringResource(R.string.confirm_again), ButtonLook.BlueOutline, taps.onSendAgain, Modifier.fillMaxWidth())
        }
    }
    WhatWentWrong(form.problem)
    GoButton(if (form.isBusy) R.string.logging_in else R.string.account_log_in, form, taps)
    OrGoogle(form, taps)
}

/** For a typing mistake in an email that isn't confirmed yet. [oldEmail] is the one with the mistake. */
@Composable
fun ChangeEmailPage(oldEmail: String, form: AccountForm, taps: AccountTaps) = Page(stringResource(R.string.change_email_title), taps.onBack) {
    if (form.problem == AccountResult.Problem.AlreadyConfirmed) {
        NothingHere(
            stringResource(R.string.already_confirmed),
            stringResource(R.string.already_confirmed_details, emailInSentence(oldEmail)),
            stringResource(R.string.back_to_profile),
            taps.onBack,
        )
        return@Page
    }
    Text(stringResource(R.string.change_email_details, emailInSentence(oldEmail)), Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.bodyLarge)
    EmailInput(R.string.field_right_email, form, taps)
    if (form.problem == AccountResult.Problem.EmailTaken) {
        PageButton(stringResource(R.string.log_in_with_it), ButtonLook.BlueOutline, taps.onLogInInstead, Modifier.padding(top = 10.dp).fillMaxWidth())
    }
    Spacer(Modifier.height(16.dp))
    PasswordInput(
        R.string.field_your_password,
        form.password,
        taps.onPassword,
        mistake = when {
            AccountMistake.PasswordMissing in form.mistakes -> R.string.mistake_password_too
            form.problem == AccountResult.Problem.WrongEmailOrPassword -> R.string.mistake_not_your_password
            else -> null
        },
        whenDone = taps.onGo,
    )
    WhatWentWrong(form.problem)
    GoButton(if (form.isBusy) R.string.changing_it else R.string.change_it, form, taps)
}

@Composable
private fun EmailInput(label: Int, form: AccountForm, taps: AccountTaps) {
    val mistake = when {
        form.problem == AccountResult.Problem.EmailTaken -> R.string.mistake_email_taken
        AccountMistake.EmailInvalid in form.mistakes || form.problem == AccountResult.Problem.EmailInvalid -> R.string.mistake_email
        else -> null
    }
    TextInput(
        label = stringResource(label),
        value = form.email,
        onChange = taps.onEmail,
        onLeave = {},
        example = "",
        modifier = Modifier.semantics { contentType = ContentType.Username + ContentType.EmailAddress },
        mistake = mistake?.let { stringResource(it) },
        keyboard = EmailKeyboard,
    )
}

/** Also on the page for deleting a profile. A [isNew] one makes the phone offer to remember it. */
@Composable
internal fun PasswordInput(
    label: Int,
    value: String,
    onChange: (String) -> Unit,
    mistake: Int?,
    isNew: Boolean = false,
    whenDone: (() -> Unit)? = null,
) = TextInput(
    label = stringResource(label),
    value = value,
    onChange = onChange,
    onLeave = {},
    example = "",
    modifier = Modifier.semantics { contentType = if (isNew) ContentType.NewPassword else ContentType.Password },
    mistake = mistake?.let { stringResource(it) },
    keyboard = KeyboardOptions(
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Password,
        imeAction = if (whenDone == null) ImeAction.Next else ImeAction.Go,
    ),
    hides = true,
    whenDone = whenDone?.let { KeyboardActions { it() } } ?: KeyboardActions.Default,
)

/** The problems that aren't about one field. */
@Composable
private fun WhatWentWrong(problem: AccountResult.Problem?) {
    val text = when (problem) {
        AccountResult.Problem.TooManyTries -> R.string.account_many_tries
        AccountResult.Problem.NoConnection -> R.string.account_offline
        AccountResult.Problem.SomethingElse -> R.string.problem_else
        else -> return
    }
    Notice(stringResource(text), Modifier.padding(top = 16.dp))
}

@Composable
private fun GoButton(text: Int, form: AccountForm, taps: AccountTaps) =
    PageButton(stringResource(text), ButtonLook.Blue, taps.onGo, Modifier.padding(top = 16.dp).fillMaxWidth(), enabled = !form.isBusy)

@Composable
private fun OrGoogle(form: AccountForm, taps: AccountTaps) {
    Row(
        Modifier.padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { Line() }
        Text(stringResource(R.string.or), color = Lottery.colors.quietText, style = MaterialTheme.typography.bodyLarge)
        Box(Modifier.weight(1f)) { Line() }
    }
    PageButton(stringResource(R.string.with_google), ButtonLook.BlueOutline, taps.onGoogle, Modifier.fillMaxWidth(), enabled = !form.isBusy)
}
