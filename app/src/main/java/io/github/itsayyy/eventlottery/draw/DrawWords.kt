package io.github.itsayyy.eventlottery.draw

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.dayAndTimeText
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.finding.spotsText
import io.github.itsayyy.eventlottery.finding.text
import io.github.itsayyy.eventlottery.finding.timeLeft

/** What the big button does. */
internal enum class DrawTap {
    Draw,

    /** Shows everyone who was picked right away. */
    Skip,
    TellAgain,
    SeePeople,
    Edit,
}

/** The big button, and [why] it can't be used or what went wrong. */
internal data class FootWords(val button: String, val tap: DrawTap, val why: String? = null, val isEnabled: Boolean = true)

/** The line under the event's name. */
@Composable
internal fun sumText(before: EventWithPeople, drawing: Drawing, drawn: Int, isDrawing: Boolean, isSettled: Boolean): String {
    val event = before.event
    val waiting = numberText(before.people.waiting.size)
    return when {
        isSettled -> stringResource(R.string.draw_time_to_answer, pluralStringResource(R.plurals.days, event.answerDays, numberText(event.answerDays)))
        isDrawing && drawing is Drawing.Done && drawn > 0 -> stringResource(R.string.draw_so_far, numberText(drawn), numberText(drawing.picked.size))
        isDrawing && !before.isForEveryone -> stringResource(R.string.draw_shuffling)
        before.freeSpots <= 0 -> stringResource(R.string.draw_all_taken, spotsText(event.spots))
        before.isFirstDraw -> stringResource(R.string.event_waiting_for, waiting, spotsText(before.freeSpots))
        else -> stringResource(R.string.draw_opened_up, spotsText(before.freeSpots), waiting)
    }
}

@Composable
internal fun footWords(before: EventWithPeople, isOld: Boolean, drawing: Drawing, isDrawing: Boolean, isSettled: Boolean): FootWords = when {
    isSettled -> if ((drawing as? Drawing.Done)?.telling == Telling.Failed) {
        FootWords(stringResource(R.string.draw_tell_again), DrawTap.TellAgain, stringResource(R.string.draw_not_told))
    } else {
        FootWords(stringResource(R.string.draw_see_picked), DrawTap.SeePeople)
    }
    isDrawing -> FootWords(stringResource(R.string.draw_skip), DrawTap.Skip)
    before.moment == DrawMoment.NobodyJoined ->
        FootWords(stringResource(R.string.draw_edit), DrawTap.Edit, stringResource(R.string.draw_nobody_why), isEnabled = !isOld)
    before.moment == DrawMoment.NobodyLeft -> FootWords(stringResource(R.string.button_see_people), DrawTap.SeePeople)
    isOld -> FootWords(drawText(before), DrawTap.Draw, stringResource(R.string.draw_offline), isEnabled = false)
    before.moment == DrawMoment.TooEarly -> FootWords(drawText(before), DrawTap.Draw, tooEarlyText(before), isEnabled = false)
    before.moment == DrawMoment.NoFreeSpots ->
        FootWords(drawText(before), DrawTap.Draw, stringResource(R.string.draw_no_spots), isEnabled = false)
    drawing is Drawing.Failed -> FootWords(
        stringResource(R.string.button_try_again),
        DrawTap.Draw,
        stringResource(if (drawing.why == Problem.NoConnection) R.string.draw_failed_offline else R.string.draw_failed),
    )
    else -> FootWords(drawText(before), DrawTap.Draw)
}

/** Says exactly how many names come out. Someone who leaves changes it right away. */
@Composable
internal fun drawText(before: EventWithPeople): String {
    val names = before.namesToDraw
    return when {
        names <= 0 -> stringResource(R.string.button_draw)
        before.isForEveryone && before.moment == DrawMoment.Ready -> stringResource(R.string.draw_everyone)
        before.isFirstDraw -> pluralStringResource(R.plurals.draw_names, names, numberText(names))
        else -> pluralStringResource(R.plurals.draw_more_names, names, numberText(names))
    }
}

@Composable
internal fun tooEarlyText(before: EventWithPeople): String {
    val event = before.event
    return if (event.registrationAt(before.now) == Registration.NotOpenYet) {
        stringResource(R.string.draw_not_open, event.registrationOpensAt.toInstant().dayAndTimeText())
    } else {
        stringResource(R.string.draw_too_early, timeLeft(before.now, event.registrationClosesAt.toInstant()).text())
    }
}
