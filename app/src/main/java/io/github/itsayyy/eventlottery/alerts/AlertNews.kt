package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.Turn
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.data.turnAt
import io.github.itsayyy.eventlottery.draw.faceDownResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.Standing
import io.github.itsayyy.eventlottery.finding.foil
import io.github.itsayyy.eventlottery.finding.standingOf
import java.time.Duration
import java.time.Instant

/**
 * What an alert says right now. The saved alert only says that something happened. This is how it stands since
 * then, so a question that was answered never asks again.
 */
sealed interface News {
    /** Whether someone has to do something. These come first, and the bar counts them. */
    val needsAnswer: Boolean get() = false

    /**
     * Names were drawn, and they haven't turned their card. It's the same whether they were picked or not.
     * [answerBy] is null once that time is over.
     */
    data class ResultReady(val answerBy: Instant?, val isLastDay: Boolean) : News {
        override val needsAnswer get() = true
    }

    data class Picked(val answerBy: Instant, val isLastDay: Boolean) : News {
        override val needsAnswer get() = true
    }

    data object Going : News
    data object NotPicked : News
    data object GaveUpSpot : News
    data object DidNotAnswer : News
    data object SpotTakenBack : News

    /** Names were drawn, and it's not about them any more, like for someone who left. */
    data object NamesDrawn : News

    /** To a private event. [byOwner] is false when a co-organizer sent it, because only the owner's name is on the event. */
    data class Invited(val byOwner: Boolean) : News {
        override val needsAnswer get() = true
    }

    data object InDraw : News
    data object LeftDraw : News

    /** [canUndo] is whether a yes could still work. */
    data class SaidNo(val toHelping: Boolean, val canUndo: Boolean) : News

    /** They didn't answer in time, or the organizer took the invite back. */
    data object InviteOver : News

    /** [loss] is what they give up by saying yes. */
    data class AskedToHelp(val loss: HelpResult?) : News {
        override val needsAnswer get() = true
    }

    data object NowCoOrganizer : News

    /** [until] is null when the phone has no connection to look it up. */
    data class AskedToTakeOver(val until: Instant?) : News {
        override val needsAnswer get() = true
    }

    data object NowOwner : News

    /** They said no, ran out of time, or the owner changed their mind. */
    data class DidNotTakeOver(val stillHelps: Boolean) : News

    /** An organizer's own words. */
    data class Message(val text: String) : News
    data class NobodyTookOver(val text: String) : News
    data class EventRemoved(val text: String) : News

    /** Something an organizer can do. It never counts as waiting for an answer. */
    data class Suggestion(val nudge: Nudge) : News
}

/** One row in the list of alerts. */
data class AlertRow(
    /** Stays the same when the news changes. */
    val key: String,
    val news: News,
    val eventId: String,
    val eventName: String,
    /** Null when it can't be opened, like a private event whose invite is gone. */
    val event: Event?,
    /** What the event's card says for this person. */
    val foil: FoilWord?,
    val at: Instant,
    val isNew: Boolean,
    /** The newest first. Two draws of one event share a row, because only the last one counts. */
    val alerts: List<Alert> = emptyList(),
)

/** What else is known about one event. */
data class AboutEvent(
    val event: Event? = null,
    val entry: Entry? = null,
    val invite: Invite? = null,
    /** False when the phone has no connection, and nothing about invites was saved on it. */
    val knowsInvites: Boolean = true,
    val handover: Live<Handover?> = Live.Here(null),
)

/** Turns someone's [alerts] into rows, with the newest one first. */
fun rowsFor(alerts: List<Alert>, about: Map<String, AboutEvent>, me: String, now: Instant): List<AlertRow> {
    fun aboutEventOf(alert: Alert) = about[alert.eventId] ?: AboutEvent()
    val rows = alerts
        .groupBy { it.rowKey(aboutEventOf(it).event) }
        .map { (key, group) -> rowFor(key, group, aboutEventOf(group.first()), me, now) }
    val withResult = rows.filter { it.key.startsWith(RESULT) }.map { it.eventId }.toSet()
    return rows
        // Once names are drawn, the result says more than "You're in the draw".
        .filterNot { it.key.startsWith(INVITE) && it.eventId in withResult && about[it.eventId]?.entry != null }
        .sortedByDescending { it.at }
}

private const val RESULT = "result"
private const val INVITE = "invite"

/** Alerts with the same key share a row. */
private fun Alert.rowKey(event: Event?): String {
    val subject = when (kind) {
        AlertKind.MESSAGE -> return "message $id"
        AlertKind.CHOSEN, AlertKind.NOT_CHOSEN -> RESULT
        AlertKind.WAITING_LIST_INVITE, AlertKind.CO_ORGANIZER_INVITE -> INVITE
        AlertKind.HANDOVER -> "handover"
        AlertKind.HANDOVER_REFUSED -> "refused"
        AlertKind.EVENT_REMOVED -> "removed"
    }
    // Nothing else about a removed event matters any more.
    return if (event?.removed == true) "removed $eventId" else "$subject $eventId"
}

private fun rowFor(key: String, alerts: List<Alert>, about: AboutEvent, me: String, now: Instant): AlertRow {
    val newest = alerts.first()
    val event = about.event
    val news = when {
        event?.removed == true && newest.kind != AlertKind.MESSAGE ->
            News.EventRemoved(alerts.find { it.kind == AlertKind.EVENT_REMOVED }?.text.orEmpty())
        else -> when (newest.kind) {
            AlertKind.CHOSEN, AlertKind.NOT_CHOSEN -> about.result(me, now)
            AlertKind.WAITING_LIST_INVITE, AlertKind.CO_ORGANIZER_INVITE ->
                if (about.knowsInvites) about.invite(me, now) else News.Message(newest.text)
            AlertKind.HANDOVER -> about.handover(me, now)
            AlertKind.HANDOVER_REFUSED -> News.NobodyTookOver(newest.text)
            AlertKind.EVENT_REMOVED -> News.EventRemoved(newest.text)
            AlertKind.MESSAGE -> News.Message(newest.text)
        }
    }
    // Null for a moment when this phone just sent it to itself.
    val sentAt = newest.sentAt?.toInstant() ?: now
    // A day before the time to answer runs out, it comes back to the top as if it were new.
    val at = maxOf(sentAt, news.lastDayStart ?: sentAt)
    val readAt = newest.readAt?.toInstant()
    return AlertRow(
        key = key,
        news = news,
        eventId = newest.eventId,
        eventName = event?.name ?: newest.eventName,
        event = event,
        foil = about.foil(me, now),
        at = at,
        isNew = readAt == null || readAt < at,
        alerts = alerts,
    )
}

private val News.lastDayStart: Instant?
    get() = when {
        this is News.ResultReady && isLastDay -> answerBy
        this is News.Picked && isLastDay -> answerBy
        else -> null
    }?.minus(ONE_DAY)

private val ONE_DAY = Duration.ofDays(1)

/** With one day to answer, the last day starts with the draw itself, and people hear about that anyway. */
private fun Event.isLastDay(answerBy: Instant, now: Instant) = answerDays > 1 && now >= answerBy - ONE_DAY && now < answerBy

private fun AboutEvent.result(me: String, now: Instant): News {
    if (event == null || entry == null) return News.NamesDrawn
    val faceDown = event.faceDownResult(entry, now)
    if (faceDown != null) {
        val answerBy = faceDown.toInstant() + Duration.ofDays(event.answerDays.toLong())
        return News.ResultReady(answerBy.takeIf { now < it }, event.isLastDay(answerBy, now))
    }
    return when (val standing = event.standingOf(me, entry, now)) {
        is Standing.Picked -> News.Picked(standing.answerBy, event.isLastDay(standing.answerBy, now))
        Standing.Going -> News.Going
        Standing.NotPicked -> News.NotPicked
        is Standing.GaveUpSpot -> News.GaveUpSpot
        Standing.DidNotAnswer -> News.DidNotAnswer
        Standing.CancelledByOrganizer -> News.SpotTakenBack
        // A card that is still face down was handled above.
        is Standing.InDraw, is Standing.NotIn, is Standing.Organizer, Standing.ResultReady, Standing.Removed -> News.NamesDrawn
    }
}

private fun AboutEvent.invite(me: String, now: Instant): News {
    if (event == null || invite == null) return News.InviteOver
    return when (invite.kind) {
        InviteKind.CO_ORGANIZER -> when {
            me in event.organizerIds -> News.NowCoOrganizer
            invite.status == InviteStatus.PENDING -> News.AskedToHelp(entry?.let { event.lossFromHelping(it, now) })
            invite.status == InviteStatus.DECLINED -> News.SaidNo(toHelping = true, canUndo = true)
            else -> News.InviteOver
        }
        InviteKind.WAITING_LIST -> {
            val canJoin = event.registrationAt(now) != Registration.Closed
            when {
                entry != null -> News.InDraw
                invite.status == InviteStatus.PENDING -> if (canJoin) News.Invited(byOwner = invite.invitedBy == event.ownerId) else News.InviteOver
                invite.status == InviteStatus.DECLINED -> News.SaidNo(toHelping = false, canUndo = canJoin)
                else -> News.LeftDraw
            }
        }
    }
}

private fun AboutEvent.handover(me: String, now: Instant): News {
    if (event == null) return News.DidNotTakeOver(stillHelps = false)
    val passed = News.DidNotTakeOver(stillHelps = me in event.organizerIds)
    if (event.ownerId == me) return News.NowOwner
    return when (handover) {
        is Live.Here -> {
            val turn = handover.value?.turnAt(now, event)
            if (turn is Turn.Of && turn.userId == me) News.AskedToTakeOver(turn.until) else passed
        }
        // The database only shows it to whoever is asked right now.
        is Live.Failed -> if (handover.why == Problem.NoConnection) News.AskedToTakeOver(until = null) else passed
        Live.Loading -> News.AskedToTakeOver(until = null)
    }
}

/** Never more than they know themselves, so it stays "In draw" until they turn their card. */
private fun AboutEvent.foil(me: String, now: Instant): FoilWord? {
    if (event == null || entry == null) return null
    return event.standingOf(me, entry, now).foil
}
