package io.github.itsayyy.eventlottery.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.ChoiceRow
import io.github.itsayyy.eventlottery.parts.EventRow
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.parts.SectionTitle
import io.github.itsayyy.eventlottery.parts.breakableName
import io.github.itsayyy.eventlottery.parts.emailInSentence
import io.github.itsayyy.eventlottery.parts.faceOf
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant

class DeletingTaps(
    val onBack: () -> Unit,
    val onHandOver: (OwnEvent) -> Unit = {},
    val onTakeDown: (OwnEvent) -> Unit = {},
    val onPassword: (String) -> Unit = {},
    val onDelete: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
)

/** Says what goes, and asks what should happen to each event they run. [me] is their ID. */
@Composable
fun DeleteProfilePage(
    state: DeletingState,
    me: String,
    account: Account?,
    now: Instant,
    posterOf: @Composable (eventId: String) -> Live<Poster?>,
    taps: DeletingTaps,
) {
    val events = state.events
    if (events !is Live.Here) {
        Page(stringResource(R.string.delete_title), taps.onBack) { NotHereYet(events, stringResource(R.string.delete_what), taps.onTryAgain) }
        return
    }
    val noticePlace = remember { BringIntoViewRequester() }
    val passwordPlace = remember { BringIntoViewRequester() }
    var tries by remember { mutableIntStateOf(0) }
    GoToProblem(state, tries, noticePlace, passwordPlace)
    val onDelete = {
        tries++
        taps.onDelete()
    }
    Page(
        title = stringResource(R.string.delete_title),
        onBack = taps.onBack,
        foot = {
            PageButton(
                stringResource(if (state.isBusy) R.string.deleting_now else R.string.delete_title),
                ButtonLook.Dark,
                onDelete,
                Modifier.fillMaxWidth(),
                enabled = !state.isBusy,
            )
        },
    ) {
        state.noticeText()?.let { Notice(it, Modifier.bringIntoViewRequester(noticePlace).padding(bottom = 18.dp)) }
        Text(stringResource(R.string.delete_details), style = MaterialTheme.typography.bodyLarge)
        if (events.value.isNotEmpty()) {
            SectionTitle(stringResource(R.string.delete_events))
            events.value.forEachIndexed { index, own ->
                if (index > 0) Line()
                EventToDecide(own, state.choices[own.event.id], own.onlyDown(me, now), posterOf, taps)
            }
        }
        if (account != null) {
            SectionTitle(stringResource(R.string.delete_proof))
            if (account.hasPassword) {
                Column(Modifier.bringIntoViewRequester(passwordPlace)) {
                    PasswordInput(
                        R.string.field_your_password,
                        state.password,
                        taps.onPassword,
                        mistake = when (state.problem) {
                            DeletingProblem.PasswordMissing -> R.string.delete_password_missing
                            DeletingProblem.PasswordWrong -> R.string.mistake_not_your_password
                            else -> null
                        },
                        whenDone = onDelete,
                    )
                }
            } else {
                Text(stringResource(R.string.delete_google, emailInSentence(account.email)), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Scrolls to what went wrong, also when they try again. On a small phone it can be above or below what they see. */
@Composable
private fun GoToProblem(state: DeletingState, tries: Int, noticePlace: BringIntoViewRequester, passwordPlace: BringIntoViewRequester) {
    // The title stays over the top of the page, so the notice needs room above it.
    val roomForTitle = with(LocalDensity.current) { 150.dp.toPx() }
    LaunchedEffect(tries, state.isBusy, state.problem, state.changed) {
        if (state.isBusy || (state.problem == null && state.changed.isEmpty())) return@LaunchedEffect
        // The words have to be there first.
        withFrameNanos { }
        if (state.problem == DeletingProblem.PasswordMissing || state.problem == DeletingProblem.PasswordWrong) {
            passwordPlace.bringIntoView()
        } else {
            noticePlace.bringIntoView(Rect(left = 0f, top = -roomForTitle, right = 1f, bottom = 1f))
        }
    }
}

@Composable
private fun EventToDecide(
    own: OwnEvent,
    choice: EventChoice?,
    onlyDown: OnlyDown?,
    posterOf: @Composable (eventId: String) -> Live<Poster?>,
    taps: DeletingTaps,
) {
    val event = own.event
    val poster = if (event.hasPoster) (posterOf(event.id) as? Live.Here)?.value else null
    EventRow(faceOf(event, poster)) {
        val type = MaterialTheme.typography
        Text(event.name, style = type.titleMedium)
        if (onlyDown != null) Text(stringResource(onlyDown.text), color = Lottery.colors.quietText, style = type.bodyLarge)
        Column(Modifier.selectableGroup()) {
            if (onlyDown == null) {
                ChoiceRow(
                    stringResource(R.string.delete_hand_over),
                    (choice as? EventChoice.HandOver)?.text() ?: stringResource(R.string.delete_hand_over_details),
                    isChosen = choice is EventChoice.HandOver,
                ) { taps.onHandOver(own) }
            }
            ChoiceRow(
                stringResource(R.string.delete_take_down),
                stringResource(R.string.delete_take_down_details),
                isChosen = choice == EventChoice.TakeDown,
            ) { taps.onTakeDown(own) }
        }
    }
}

private val OnlyDown.text: Int
    get() = when (this) {
        OnlyDown.NobodyHelps -> R.string.delete_nobody_helps
        OnlyDown.NoTimeLeft -> R.string.delete_no_time
        OnlyDown.LastOrganizer -> R.string.delete_last_organizer
    }

/** Like "Priya Raman, then Tomas. Each gets 1 day." */
@Composable
private fun EventChoice.HandOver.text(): String {
    val unknown = stringResource(R.string.people_no_name)
    val then = stringResource(R.string.delete_then)
    val names = people.joinToString(then) { breakableName(it.name).ifBlank { unknown } }
    val isDays = hoursEach % 24 == 0
    val amount = if (isDays) hoursEach / 24 else hoursEach
    val time = pluralStringResource(if (isDays) R.plurals.days else R.plurals.hours, amount, numberText(amount))
    return stringResource(if (people.size == 1) R.string.delete_asks_one else R.string.delete_asks_more, names, time)
}

/** What isn't about the password field. */
@Composable
private fun DeletingState.noticeText(): String? = when {
    changed.isNotEmpty() -> stringResource(R.string.delete_changed, changed.joinToString())
    else -> when (problem) {
        null, DeletingProblem.PasswordMissing, DeletingProblem.PasswordWrong -> null
        DeletingProblem.OtherGoogleAccount -> stringResource(R.string.delete_other_google)
        DeletingProblem.ManyTries -> stringResource(R.string.account_many_tries)
        DeletingProblem.NoConnection -> stringResource(R.string.delete_offline)
        DeletingProblem.SomethingElse -> stringResource(R.string.delete_failed)
    }
}

@Composable
internal fun deleteQuestion() = Ask(
    title = stringResource(R.string.delete_question),
    details = stringResource(R.string.delete_question_details),
    yes = stringResource(R.string.delete_yes),
    no = stringResource(R.string.delete_no),
    look = ButtonLook.Dark,
)
