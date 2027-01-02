package io.github.itsayyy.eventlottery.alerts

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.dayAndTimeText
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.finding.spotsText
import io.github.itsayyy.eventlottery.finding.text
import io.github.itsayyy.eventlottery.finding.timeLeft
import io.github.itsayyy.eventlottery.finding.timeText
import java.time.Instant

/** What one row in the list says. The last button is the main one. */
data class RowWords(val title: String, val details: String, val buttons: List<RowButton> = emptyList())

data class RowButton(@StringRes val text: Int, val look: ButtonLook, val tap: RowTap)

/** Everything a button in the list can do. */
enum class RowTap { TurnCard, Answer, Join, SayNo, UndoNo, CoOrganize, TakeOver, RefuseEvent, DrawNames, Write }

private val undo = listOf(RowButton(R.string.button_undo, ButtonLook.BlueOutline, RowTap.UndoNo))
private val noThanks = RowButton(R.string.button_no_thanks, ButtonLook.BlueOutline, RowTap.SayNo)

@Composable
fun wordsFor(row: AlertRow, now: Instant): RowWords {
    val name = row.eventName
    val owner = row.event?.ownerName.orEmpty()
    return when (val news = row.news) {
        is News.ResultReady -> readyWords(name, news)
        is News.Picked -> pickedWords(name, news, now)
        News.Going -> RowWords(
            stringResource(R.string.event_going),
            row.event?.let { stringResource(R.string.alert_going_details, name, it.dayText(), it.timeText()) } ?: name,
        )
        News.NotPicked -> RowWords(stringResource(R.string.event_not_picked), stringResource(R.string.alert_not_picked_details, name))
        News.GaveUpSpot -> RowWords(stringResource(R.string.event_gave_up), name)
        News.DidNotAnswer -> RowWords(stringResource(R.string.event_late), name)
        News.SpotTakenBack -> RowWords(stringResource(R.string.event_cancelled), name)
        News.NamesDrawn -> RowWords(stringResource(R.string.notification_drawn), name)

        is News.Invited -> invitedWords(row, news)
        News.InDraw -> RowWords(stringResource(R.string.alert_in_draw), name)
        News.LeftDraw -> RowWords(stringResource(R.string.event_left), name)
        is News.SaidNo -> RowWords(
            stringResource(R.string.alert_said_no),
            if (news.toHelping) stringResource(R.string.alert_said_no_to_helping, name) else name,
            if (news.canUndo) undo else emptyList(),
        )
        News.InviteOver -> RowWords(stringResource(R.string.alert_invite_over_title), name)
        is News.AskedToHelp -> RowWords(
            stringResource(R.string.alert_help),
            stringResource(R.string.alert_help_details, owner, name, stringResource(news.loss.warning)),
            listOf(noThanks, RowButton(R.string.button_co_organize, ButtonLook.Blue, RowTap.CoOrganize)),
        )
        News.NowCoOrganizer -> RowWords(stringResource(R.string.alert_helping), stringResource(R.string.alert_helping_details, name))

        is News.AskedToTakeOver -> RowWords(
            stringResource(R.string.alert_over, name),
            news.until?.let { stringResource(R.string.alert_over_details, owner, it.dayAndTimeText()) }
                ?: stringResource(R.string.alert_over_details_offline, owner),
            listOf(noThanks.copy(tap = RowTap.RefuseEvent), RowButton(R.string.button_take_over, ButtonLook.Blue, RowTap.TakeOver)),
        )
        News.NowOwner -> RowWords(stringResource(R.string.alert_owner), stringResource(R.string.alert_owner_details, name))
        is News.DidNotTakeOver -> RowWords(
            stringResource(R.string.alert_not_owner),
            if (news.stillHelps) stringResource(R.string.alert_not_owner_details, name) else name,
        )

        is News.Message -> RowWords(name, news.text)
        is News.NobodyTookOver -> RowWords(stringResource(R.string.alert_nobody, name), news.text)
        is News.EventRemoved -> RowWords(
            stringResource(R.string.alert_event_removed, name),
            news.text.ifBlank { stringResource(R.string.alert_event_removed_details) },
        )
        is News.Suggestion -> suggestionWords(news.nudge, now)
    }
}

/** The same for everyone, picked or not. */
@Composable
private fun readyWords(name: String, news: News.ResultReady) = RowWords(
    title = stringResource(if (news.isHurrying) R.string.reminder_turn else R.string.alert_ready),
    details = news.answerBy?.let { stringResource(R.string.reminder_turn_details, name, it.dayAndTimeText()) } ?: name,
    buttons = listOf(RowButton(R.string.button_turn_card, ButtonLook.Burgundy, RowTap.TurnCard)),
)

@Composable
private fun pickedWords(name: String, news: News.Picked, now: Instant): RowWords {
    val answerBy = news.answerBy.dayAndTimeText()
    val button = listOf(RowButton(R.string.button_answer, ButtonLook.Burgundy, RowTap.Answer))
    return if (news.isHurrying) {
        RowWords(
            stringResource(R.string.reminder_accept, timeLeft(now, news.answerBy).text()),
            stringResource(R.string.alert_picked_soon_details, name, answerBy),
            button,
        )
    } else {
        RowWords(stringResource(R.string.event_picked), stringResource(R.string.alert_picked_details, name, answerBy), button)
    }
}

@Composable
private fun invitedWords(row: AlertRow, news: News.Invited): RowWords {
    val waiting = row.event?.let { stringResource(R.string.event_waiting_for, numberText(it.waitingCount), spotsText(it.spots)) }.orEmpty()
    return RowWords(
        if (news.byOwner) stringResource(R.string.alert_invited, row.event?.ownerName.orEmpty()) else stringResource(R.string.alert_invited_by_co_organizer),
        stringResource(R.string.alert_invited_details, row.eventName, waiting),
        listOf(noThanks, RowButton(R.string.button_join, ButtonLook.Blue, RowTap.Join)),
    )
}

@Composable
private fun suggestionWords(nudge: Nudge, now: Instant): RowWords {
    val button = when (nudge) {
        is Nudge.DrawNames -> RowButton(R.string.button_draw, ButtonLook.BlueOutline, RowTap.DrawNames)
        is Nudge.Tomorrow, is Nudge.NotAnswered -> RowButton(R.string.button_write, ButtonLook.BlueOutline, RowTap.Write)
    }
    return RowWords(nudge.title(LocalResources.current), nudge.details(LocalResources.current, now), listOf(button))
}

@get:StringRes
private val HelpResult?.warning: Int
    get() = when (this) {
        HelpResult.LeavesDraw -> R.string.alert_help_leaves
        HelpResult.GivesUpSpot -> R.string.alert_help_gives_up
        HelpResult.LeavesUnseenResult -> R.string.alert_help_unseen
        else -> R.string.alert_help_not_in
    }
