package io.github.itsayyy.eventlottery.finding

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import java.time.Instant

/** What the event page says and offers at one moment. */
data class PageWords(
    val headline: String,
    val details: String?,
    /** Next to the button. Null when the button says it all. */
    val status: String?,
    /** Burgundy is for what's about the lottery, blue for the rest. */
    val isAboutTheDraw: Boolean = false,
    val buttons: List<PageButton> = emptyList(),
)

data class PageButton(@StringRes val text: Int, val look: ButtonLook, val tap: PageTap)

enum class ButtonLook {
    Blue,
    BlueOutline,
    Burgundy,
    BurgundyOutline,

    /** For deleting or removing something, because burgundy is only for the lottery. */
    Dark,
}

/** Everything the buttons at the bottom of the page can do. */
enum class PageTap {
    Join,
    Leave,
    Accept,
    Decline,
    UndoDecline,

    /** Shows the question before something that can't be undone, or that gives a spot away. */
    AskFirst,
    Cancel,
    SeePeople,
    DrawNames,
    TurnCard,
    InvitePeople,
    SeeWhatsOn,
    TryAgain,
}

/** What the card's foil says. Null for someone who isn't in the draw. */
val Standing.foil: FoilWord?
    get() = when (this) {
        is Standing.InDraw, Standing.ResultReady, Standing.NotPicked -> FoilWord.InDraw
        is Standing.Picked -> FoilWord.Picked
        Standing.Going -> FoilWord.Going
        else -> null
    }

/**
 * [isAsking] is true after [PageTap.AskFirst], until the person decides. [justLeft] is true from leaving until
 * they close the page, so they can undo it.
 */
@Composable
fun wordsFor(details: EventDetails, now: Instant, isOld: Boolean, isAsking: Boolean, justLeft: Boolean): PageWords {
    val event = details.event
    val waiting = stringResource(R.string.event_waiting_for, numberText(event.waitingCount), spotsText(event.spots))
    val words = when (val standing = details.standing) {
        is Standing.NotIn -> notInWords(event, standing.registration, now, waiting, justLeft)
        is Standing.InDraw -> inDrawWords(event, standing.canComeBack, now, waiting, isAsking)
        Standing.ResultReady -> PageWords(
            headline = stringResource(R.string.event_drawn),
            details = drawnDetails(event),
            status = stringResource(R.string.event_result_ready),
            isAboutTheDraw = true,
            buttons = listOf(PageButton(R.string.button_turn_card, ButtonLook.Burgundy, PageTap.TurnCard)),
        )
        Standing.NotPicked -> notPickedWords(isAsking)
        is Standing.Picked -> pickedWords(standing.answerBy, isAsking)
        Standing.Going -> goingWords(isAsking)
        is Standing.GaveUpSpot -> gaveUpWords(standing.canUndo)
        Standing.DidNotAnswer -> PageWords(
            headline = stringResource(R.string.event_late),
            details = stringResource(R.string.event_late_details),
            status = stringResource(R.string.event_spot_gone),
        )
        Standing.CancelledByOrganizer -> PageWords(
            headline = stringResource(R.string.event_cancelled),
            details = stringResource(R.string.event_cancelled_details),
            status = stringResource(R.string.event_spot_gone),
        )
        is Standing.Organizer -> organizerWords(event, standing.role, now, waiting)
        Standing.Removed -> PageWords(
            headline = stringResource(R.string.event_removed),
            details = stringResource(R.string.event_removed_details),
            status = null,
            buttons = listOf(PageButton(R.string.button_whats_on, ButtonLook.Blue, PageTap.SeeWhatsOn)),
        )
    }
    return if (isOld) words.whileOffline(details.standing) else words
}

/** Without a connection nothing can be saved, so the buttons go and the page says why. */
@Composable
private fun PageWords.whileOffline(standing: Standing): PageWords = when (standing) {
    // The phone already knows the result, so the card can be turned over without a connection.
    Standing.Removed, Standing.ResultReady -> this
    else -> copy(
        details = stringResource(R.string.event_old_details),
        status = stringResource(
            when (standing) {
                is Standing.NotIn -> if (standing.registration == Registration.Open) R.string.event_offline else R.string.event_offline_other
                is Standing.InDraw, Standing.NotPicked -> R.string.event_offline_in
                else -> R.string.event_offline_other
            },
        ),
        isAboutTheDraw = false,
        buttons = emptyList(),
    )
}

@Composable
private fun notInWords(event: Event, registration: Registration, now: Instant, waiting: String, justLeft: Boolean): PageWords =
    when (registration) {
        Registration.Open -> {
            val left = timeLeft(now, until = event.registrationClosesAt.toDate().toInstant()).text()
            if (justLeft) {
                PageWords(
                    headline = waiting,
                    details = stringResource(R.string.event_left_details),
                    status = stringResource(R.string.event_left),
                    buttons = listOf(PageButton(R.string.button_undo, ButtonLook.BlueOutline, PageTap.Join)),
                )
            } else {
                PageWords(
                    headline = waiting,
                    details = stringResource(if (event.verifiedOnly) R.string.event_verified_details else R.string.event_open_details, left),
                    status = stringResource(R.string.event_time_left, left),
                    buttons = listOf(PageButton(R.string.button_join, ButtonLook.Blue, PageTap.Join)),
                )
            }
        }
        Registration.NotOpenYet -> {
            val opens = event.registrationOpensAt.toDate().toInstant()
            PageWords(
                headline = spotsText(event.spots),
                details = stringResource(R.string.event_soon_details, opens.dayAndTimeText()),
                status = stringResource(
                    R.string.event_soon,
                    stringResource(R.string.day_at_time, opens.shortDayText(now), opens.timeText()),
                ),
            )
        }
        Registration.Full -> PageWords(
            headline = waiting,
            details = stringResource(R.string.event_full_details, numberText(event.waitingCount)),
            status = stringResource(R.string.event_full),
        )
        Registration.Closed -> PageWords(
            headline = waiting,
            details = stringResource(if (justLeft) R.string.event_left_details else R.string.event_closed_details),
            status = stringResource(if (justLeft) R.string.event_left else R.string.event_closed),
        )
    }

private val leave = PageButton(R.string.button_leave, ButtonLook.BlueOutline, PageTap.Leave)
private val askToLeave = leave.copy(tap = PageTap.AskFirst)

/** Once joining has closed there's no way back in, so leaving asks first. */
@Composable
private fun leavingForGood(headline: String) = PageWords(
    headline = headline,
    details = null,
    status = stringResource(R.string.event_leave_for_good),
    buttons = listOf(leave, PageButton(R.string.button_stay, ButtonLook.Blue, PageTap.Cancel)),
)

@Composable
private fun inDrawWords(event: Event, canComeBack: Boolean, now: Instant, waiting: String, isAsking: Boolean): PageWords {
    if (isAsking && !canComeBack) return leavingForGood(waiting)
    val closes = event.registrationClosesAt.toDate().toInstant()
    return PageWords(
        headline = waiting,
        details = if (now < closes) {
            stringResource(R.string.event_open_details, timeLeft(now, closes).text())
        } else {
            stringResource(R.string.event_waiting_details)
        },
        status = stringResource(R.string.event_in_draw),
        isAboutTheDraw = true,
        buttons = listOf(if (now < closes) leave else askToLeave),
    )
}

/** Everyone who was in the draw reads the same. With a spot for everyone, the number of spots would give it away. */
@Composable
private fun drawnDetails(event: Event): String {
    val names = pluralStringResource(R.plurals.names, event.drawnFrom, numberText(event.drawnFrom))
    return if (event.drawnNames >= event.drawnFrom) {
        stringResource(R.string.event_drawn_for_all, names)
    } else {
        stringResource(R.string.event_drawn_details, names, spotsText(event.drawnNames))
    }
}

@Composable
private fun notPickedWords(isAsking: Boolean): PageWords {
    val headline = stringResource(R.string.event_not_picked)
    if (isAsking) return leavingForGood(headline)
    return PageWords(
        headline = headline,
        details = stringResource(R.string.event_not_picked_details),
        status = stringResource(R.string.event_still_in),
        isAboutTheDraw = true,
        buttons = listOf(askToLeave),
    )
}

@Composable
private fun givingUp(headline: String) = PageWords(
    headline = headline,
    details = null,
    status = stringResource(R.string.event_give_up_question),
    buttons = listOf(
        PageButton(R.string.button_give_it_up, ButtonLook.BurgundyOutline, PageTap.Decline),
        PageButton(R.string.button_keep, ButtonLook.Burgundy, PageTap.Cancel),
    ),
)

@Composable
private fun pickedWords(answerBy: Instant, isAsking: Boolean): PageWords {
    val headline = stringResource(R.string.event_picked)
    if (isAsking) return givingUp(headline)
    return PageWords(
        headline = headline,
        details = stringResource(R.string.event_picked_details),
        status = stringResource(R.string.event_accept_by, answerBy.dayAndTimeText()),
        isAboutTheDraw = true,
        buttons = listOf(
            PageButton(R.string.button_decline, ButtonLook.BurgundyOutline, PageTap.AskFirst),
            PageButton(R.string.button_accept, ButtonLook.Burgundy, PageTap.Accept),
        ),
    )
}

@Composable
private fun goingWords(isAsking: Boolean): PageWords {
    val headline = stringResource(R.string.event_going)
    if (isAsking) return givingUp(headline)
    return PageWords(
        headline = headline,
        details = null,
        status = headline,
        isAboutTheDraw = true,
        buttons = listOf(PageButton(R.string.button_give_up, ButtonLook.BurgundyOutline, PageTap.AskFirst)),
    )
}

@Composable
private fun gaveUpWords(canUndo: Boolean) = PageWords(
    headline = stringResource(R.string.event_gave_up),
    details = stringResource(R.string.event_gave_up_details),
    status = stringResource(if (canUndo) R.string.event_changed_your_mind else R.string.event_spot_gone),
    buttons = if (canUndo) listOf(PageButton(R.string.button_undo, ButtonLook.BlueOutline, PageTap.UndoDecline)) else emptyList(),
)

@Composable
private fun organizerWords(event: Event, role: OrganizerRole, now: Instant, waiting: String): PageWords {
    val opens = event.registrationOpensAt.toDate().toInstant()
    val closes = event.registrationClosesAt.toDate().toInstant()
    val isOwner = role == OrganizerRole.Owner
    return PageWords(
        headline = if (event.drawnAt == null) waiting else stringResource(R.string.event_spots_taken, numberText(event.takenSpots), spotsText(event.spots)),
        details = when {
            event.drawnAt != null -> stringResource(R.string.event_yours_drawn)
            now < opens -> stringResource(R.string.event_yours_soon, opens.dayAndTimeText())
            now >= closes -> stringResource(R.string.event_yours_closed)
            else -> stringResource(
                when {
                    event.inviteOnly -> R.string.event_yours_private_open
                    isOwner -> R.string.event_yours_open
                    else -> R.string.event_helping_open
                },
                timeLeft(now, closes).text(),
            )
        },
        status = stringResource(
            when {
                !isOwner -> R.string.whats_on_co_organizer
                event.inviteOnly -> R.string.event_yours_private
                else -> R.string.event_yours
            },
        ),
        buttons = listOf(
            when {
                event.drawnAt != null -> PageButton(R.string.button_see_people, ButtonLook.Blue, PageTap.SeePeople)
                now >= closes -> PageButton(R.string.button_draw, ButtonLook.Burgundy, PageTap.DrawNames)
                event.inviteOnly -> PageButton(R.string.button_invite, ButtonLook.Blue, PageTap.InvitePeople)
                else -> PageButton(R.string.button_people, ButtonLook.Blue, PageTap.SeePeople)
            },
        ),
    )
}
