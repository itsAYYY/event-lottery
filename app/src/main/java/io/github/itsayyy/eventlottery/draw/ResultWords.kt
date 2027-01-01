package io.github.itsayyy.eventlottery.draw

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.Action
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.LeaveResult
import io.github.itsayyy.eventlottery.finding.Standing
import io.github.itsayyy.eventlottery.finding.dayAndTimeText
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.finding.spotsText

/** Everything someone can do once they've seen their result. */
enum class ResultTap {
    Accept,

    /** Asks first, because someone else can get the spot. */
    AskToDecline,
    Decline,
    Undo,

    /** Asks first, because there's no way back in once joining has closed. */
    AskToLeave,
    Leave,

    /** They changed their mind about what they were asked. */
    GoBack,
    SeeEvent,
    SeeWhatsOn,

    /** Names were drawn again in the meantime. */
    TakeNextCard,
}

internal data class ResultButton(@StringRes val text: Int, val look: ButtonLook, val tap: ResultTap)

/** What the page under the card says and offers. [link] is a quiet third way, without a border. */
internal data class ResultWords(
    val text: AnnotatedString,
    val main: ResultButton? = null,
    val other: ResultButton? = null,
    val link: ResultButton? = null,
)

/** The words while the cards are in the air. With a spot for everyone, the number of spots would give it away. */
@Composable
internal fun openingWords(size: DrawSize?): String {
    if (size == null) return stringResource(R.string.result_opening)
    val names = pluralStringResource(R.plurals.names, size.names, numberText(size.names))
    return when {
        size.names == 1 -> stringResource(R.string.result_opening_alone, names)
        size.isForEveryone -> stringResource(R.string.result_opening_all, names)
        else -> stringResource(R.string.result_opening_size, names, spotsText(size.picked))
    }
}

private val seeEvent = ResultButton(R.string.whats_on_see_the_event, ButtonLook.Blue, ResultTap.SeeEvent)
private val seeWhatsOn = ResultButton(R.string.button_whats_on, ButtonLook.Blue, ResultTap.SeeWhatsOn)

/** [isAsking] is true after one of the taps that ask first, until they decide. [tapped] is what they did last. */
@Composable
internal fun resultWords(result: ResultDetails, action: Action, isAsking: Boolean, tapped: ResultTap?): ResultWords {
    val standing = result.standing
    val words = when {
        standing == Standing.ResultReady -> ResultWords(
            AnnotatedString(stringResource(R.string.result_drawn_again)),
            ResultButton(R.string.button_turn_card, ButtonLook.Burgundy, ResultTap.TakeNextCard),
        )
        standing == Standing.Removed -> onlyTheEvent(R.string.event_removed)
        result.card.hasSpot -> spotWords(result.card, standing, isAsking)
        else -> noSpotWords(result.card, standing, isAsking)
    }
    return action.problem(result.card)?.let { problem ->
        val again = ResultButton(R.string.button_try_again, ButtonLook.Burgundy, ResultTap.Accept)
        words.copy(text = problem, main = if (tapped == ResultTap.Accept && words.main?.tap == ResultTap.Accept) again else words.main)
    } ?: words
}

@Composable
private fun onlyTheEvent(@StringRes text: Int) = ResultWords(AnnotatedString(stringResource(text)), seeEvent)

@Composable
private fun spotWords(card: DrawnCard, standing: Standing, isAsking: Boolean): ResultWords = when (standing) {
    is Standing.Picked -> if (isAsking) {
        ResultWords(
            AnnotatedString(stringResource(R.string.event_give_up_question)),
            ResultButton(R.string.button_keep, ButtonLook.Burgundy, ResultTap.GoBack),
            ResultButton(R.string.button_give_it_up, ButtonLook.BurgundyOutline, ResultTap.Decline),
        )
    } else {
        ResultWords(
            pickedText(card),
            ResultButton(R.string.button_accept, ButtonLook.Burgundy, ResultTap.Accept),
            ResultButton(R.string.button_decline, ButtonLook.BurgundyOutline, ResultTap.AskToDecline),
            ResultButton(R.string.result_later, ButtonLook.Blue, ResultTap.SeeEvent),
        )
    }
    Standing.Going -> ResultWords(
        AnnotatedString(stringResource(R.string.result_going)),
        seeEvent,
        ResultButton(R.string.button_undo, ButtonLook.BlueOutline, ResultTap.Undo),
    )
    is Standing.GaveUpSpot -> ResultWords(
        AnnotatedString(stringResource(R.string.result_gave_up)),
        seeEvent,
        ResultButton(R.string.button_undo, ButtonLook.BlueOutline, ResultTap.Undo).takeIf { standing.canUndo },
    )
    Standing.DidNotAnswer -> onlyTheEvent(R.string.event_late)
    Standing.CancelledByOrganizer -> onlyTheEvent(R.string.event_cancelled)
    else -> onlyTheEvent(R.string.event_spot_gone)
}

@Composable
private fun pickedText(card: DrawnCard): AnnotatedString {
    val date = card.answerBy.dayAndTimeText()
    val size = card.size
    return when {
        size == null -> stringResource(R.string.result_accept_by, date)
        size.isForEveryone -> stringResource(R.string.result_picked_all, date)
        size.picked == 1 -> stringResource(R.string.result_picked_alone, numberText(size.names), date)
        else -> stringResource(R.string.result_picked, numberText(size.picked), numberText(size.names), date)
    }.withBold(date)
}

@Composable
private fun noSpotWords(card: DrawnCard, standing: Standing, isAsking: Boolean): ResultWords = when (standing) {
    Standing.NotPicked, is Standing.InDraw -> if (isAsking) {
        ResultWords(
            AnnotatedString(stringResource(R.string.event_leave_for_good)),
            ResultButton(R.string.button_stay, ButtonLook.Blue, ResultTap.GoBack),
            ResultButton(R.string.button_leave, ButtonLook.BlueOutline, ResultTap.Leave),
        )
    } else {
        ResultWords(
            notPickedText(card),
            seeWhatsOn,
            ResultButton(R.string.button_leave, ButtonLook.BlueOutline, ResultTap.AskToLeave),
        )
    }
    is Standing.NotIn -> ResultWords(AnnotatedString(stringResource(R.string.result_left)), seeWhatsOn)
    else -> onlyTheEvent(R.string.result_changed)
}

@Composable
private fun notPickedText(card: DrawnCard): AnnotatedString {
    val promise = stringResource(R.string.result_still_in)
    val date = card.answerBy.dayText()
    // Someone who wasn't picked always has the numbers, because their result is the latest one.
    val size = card.size ?: DrawSize(0, 0)
    val picked = pluralStringResource(
        if (card.isFirstRound) R.plurals.result_others_picked else R.plurals.result_others_picked_again,
        size.picked,
        numberText(size.picked),
        numberText(size.names),
        date,
    )
    val next = stringResource(if (card.isFirstRound) R.string.result_round_two else R.string.result_another_round, promise)
    return "$picked $next".withBold(date, promise)
}

private fun String.withBold(vararg parts: String): AnnotatedString = buildAnnotatedString {
    append(this@withBold)
    parts.forEach { part ->
        val start = this@withBold.indexOf(part)
        if (start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, start + part.length)
    }
}

/** Why an answer didn't go through. Null when nothing went wrong, or when the page already shows what changed. */
@Composable
private fun Action.problem(card: DrawnCard): AnnotatedString? = when (this) {
    is Action.CouldNotAnswer -> when (why) {
        AnswerResult.NoConnection ->
            if (card.hasSpot) {
                val date = card.answerBy.dayAndTimeText()
                stringResource(R.string.result_offline, date).withBold(date)
            } else {
                null
            }
        AnswerResult.SpotTaken -> AnnotatedString(stringResource(R.string.problem_spot_taken))
        AnswerResult.TooLate -> AnnotatedString(stringResource(R.string.problem_too_late))
        AnswerResult.SomethingElse, AnswerResult.NoSpot -> AnnotatedString(stringResource(R.string.problem_else))
        AnswerResult.Saved, AnswerResult.EventRemoved -> null
    }
    is Action.CouldNotLeave -> when (why) {
        LeaveResult.NoConnection -> AnnotatedString(stringResource(R.string.problem_no_connection))
        LeaveResult.SomethingElse -> AnnotatedString(stringResource(R.string.problem_else))
        LeaveResult.Left, LeaveResult.AlreadyPicked -> null
    }
    else -> null
}
