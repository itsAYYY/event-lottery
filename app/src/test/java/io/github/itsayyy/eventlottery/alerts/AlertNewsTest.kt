package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.saved
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What each alert says, depending on what happened after it was sent. */
class AlertNewsTest {
    private val drawnAt = now - Duration.ofHours(2)
    private val answerBy = drawnAt + Duration.ofDays(3)
    private val drawn = swim.copy(
        registrationClosesAt = (drawnAt - Duration.ofHours(1)).saved(),
        drawnAt = drawnAt.saved(),
        answerDays = 3,
    )
    private val joined = Entry("ana", "swim", joinedAt = (drawnAt - Duration.ofHours(5)).saved())
    private val picked = joined.copy(status = EntryStatus.SELECTED, selectedAt = drawnAt.saved())

    private fun turned(entry: Entry) = entry.copy(seenDrawAt = drawnAt.saved())

    private fun alert(kind: AlertKind, id: String = kind.name, hoursAgo: Long = 1) =
        Alert(id, kind, "swim", "Learn to swim", "Hello.", id, sentAt = (now - Duration.ofHours(hoursAgo)).saved())

    private fun rows(about: AboutEvent, vararg alerts: Alert, at: Instant = now) =
        rowsFor(alerts.toList(), mapOf("swim" to about), "ana", at)

    private fun news(kind: AlertKind, about: AboutEvent, at: Instant = now) = rows(about, alert(kind), at = at).single().news

    @Test
    fun anUnturnedCardLooksTheSameWhetherTheyWerePickedOrNot() {
        val whenPicked = rows(AboutEvent(drawn, picked), alert(AlertKind.CHOSEN, "a")).single()
        val whenNot = rows(AboutEvent(drawn, joined), alert(AlertKind.NOT_CHOSEN, "a")).single()
        assertEquals(News.ResultReady(answerBy, isHurrying = false), whenPicked.news)
        assertEquals(FoilWord.InDraw, whenPicked.foil)
        assertEquals(whenPicked.copy(alerts = emptyList()), whenNot.copy(alerts = emptyList()))
    }

    @Test
    fun aTurnedCardSaysHowTheyStand() {
        fun result(entry: Entry?) = news(AlertKind.CHOSEN, AboutEvent(drawn, entry))
        assertEquals(News.Picked(answerBy, isHurrying = false), result(turned(picked)))
        assertEquals(News.NotPicked, result(turned(joined)))
        assertEquals(News.Going, result(picked.copy(status = EntryStatus.ENROLLED)))
        assertEquals(News.GaveUpSpot, result(picked.copy(status = EntryStatus.CANCELLED, cancelledBy = CancelledBy.ENTRANT)))
        assertEquals(News.SpotTakenBack, result(picked.copy(status = EntryStatus.CANCELLED, cancelledBy = CancelledBy.ORGANIZER)))
        assertEquals("after leaving", News.NamesDrawn, result(null))
    }

    @Test
    fun onTheLastDayItComesBackAsNew() {
        val read = alert(AlertKind.CHOSEN).copy(readAt = now.saved())
        val lastDay = answerBy - Duration.ofDays(1)
        val before = rows(AboutEvent(drawn, turned(picked)), read, at = lastDay.minusMillis(1)).single()
        val after = rows(AboutEvent(drawn, turned(picked)), read, at = lastDay).single()
        assertFalse(before.isNew)
        assertEquals(News.Picked(answerBy, isHurrying = true), after.news)
        assertTrue(after.isNew)
        assertEquals(lastDay, after.at)
    }

    @Test
    fun withOneDayToAnswerItComesBackSixHoursBefore() {
        val quick = AboutEvent(drawn.copy(answerDays = 1), picked)
        val sixHoursBefore = drawnAt + Duration.ofHours(18)
        val before = rows(quick, alert(AlertKind.CHOSEN), at = sixHoursBefore.minusMillis(1)).single()
        val after = rows(quick, alert(AlertKind.CHOSEN), at = sixHoursBefore).single()
        assertEquals(News.ResultReady(drawnAt + Duration.ofDays(1), isHurrying = false), before.news)
        assertEquals(News.ResultReady(drawnAt + Duration.ofDays(1), isHurrying = true), after.news)
        assertEquals(sixHoursBefore, after.at)
    }

    @Test
    fun afterTheTimeToAnswerNobodyIsAskedToHurry() {
        val late = answerBy.plusMillis(1)
        assertEquals(News.ResultReady(answerBy = null, isHurrying = false), news(AlertKind.NOT_CHOSEN, AboutEvent(drawn, joined), late))
        assertEquals(News.DidNotAnswer, news(AlertKind.CHOSEN, AboutEvent(drawn, picked), late))
    }

    @Test
    fun twoDrawsOfOneEventShareARow() {
        val rows = rows(AboutEvent(drawn, picked), alert(AlertKind.CHOSEN, "second"), alert(AlertKind.NOT_CHOSEN, "first", hoursAgo = 50))
        assertEquals(listOf("second", "first"), rows.single().alerts.map { it.id })
    }

    private val invite = Invite("ana", "swim", "Learn to swim", "Ana", invitedBy = "olga")

    private fun invited(status: InviteStatus = InviteStatus.PENDING, entry: Entry? = null, event: Event = swim) =
        news(AlertKind.WAITING_LIST_INVITE, AboutEvent(event, entry, invite.copy(status = status)))

    @Test
    fun anInviteFollowsItsAnswer() {
        assertEquals(News.Invited(byOwner = true), invited())
        assertEquals(News.InDraw, invited(InviteStatus.ACCEPTED, joined))
        assertEquals(News.LeftDraw, invited(InviteStatus.ACCEPTED))
        assertEquals(News.SaidNo(toHelping = false, canUndo = true), invited(InviteStatus.DECLINED))
    }

    @Test
    fun onceJoiningClosesAnInviteAsksNothing() {
        val closed = swim.copy(registrationClosesAt = now.saved())
        assertEquals(News.InviteOver, invited(event = closed))
        assertEquals(News.SaidNo(toHelping = false, canUndo = false), invited(InviteStatus.DECLINED, event = closed))
    }

    @Test
    fun theOwnersNameOnlyGoesWithTheirOwnInvites() {
        val byOmar = AboutEvent(swim, invite = invite.copy(invitedBy = "omar"))
        assertEquals(News.Invited(byOwner = false), news(AlertKind.WAITING_LIST_INVITE, byOmar))
    }

    @Test
    fun theResultReplacesTheInviteToTheSameDraw() {
        val about = AboutEvent(drawn, picked, invite.copy(status = InviteStatus.ACCEPTED))
        val rows = rows(about, alert(AlertKind.CHOSEN), alert(AlertKind.WAITING_LIST_INVITE, hoursAgo = 90))
        assertTrue(rows.single().news is News.ResultReady)
    }

    @Test
    fun beingAskedToHelpSaysWhatTheyWouldLose() {
        val help = invite.copy(kind = InviteKind.CO_ORGANIZER)
        fun asked(entry: Entry?, event: Event = drawn) =
            news(AlertKind.CO_ORGANIZER_INVITE, AboutEvent(event, entry, help))
        assertEquals(News.AskedToHelp(loss = null), asked(null))
        assertEquals(News.AskedToHelp(HelpResult.LeavesDraw), asked(joined, swim))
        assertEquals(News.AskedToHelp(HelpResult.LeavesUnseenResult), asked(picked))
        assertEquals(News.AskedToHelp(HelpResult.LeavesUnseenResult), asked(joined))
        assertEquals(News.AskedToHelp(HelpResult.GivesUpSpot), asked(turned(picked)))
        assertEquals(News.NowCoOrganizer, asked(null, swim.copy(organizerIds = listOf("olga", "ana"))))
    }

    @Test
    fun takingOverIsOnlyAskedWhileItIsTheirTurn() {
        val helping = swim.copy(organizerIds = listOf("olga", "ana", "ben"))
        val handover = Handover("swim", listOf("ana", "ben"), answerHours = 24, turnStartedAt = (now - Duration.ofHours(2)).saved())
        fun asked(found: Live<Handover?>, event: Event = helping) =
            news(AlertKind.HANDOVER, AboutEvent(event, handover = found))
        assertEquals(News.AskedToTakeOver(now + Duration.ofHours(22)), asked(Live.Here(handover)))
        assertEquals(News.DidNotTakeOver(stillHelps = true), asked(Live.Here(handover.copy(turn = 1))))
        assertEquals(News.DidNotTakeOver(stillHelps = true), asked(Live.Failed(Problem.NotAllowed)))
        assertEquals("offline", News.AskedToTakeOver(until = null), asked(Live.Failed(Problem.NoConnection)))
        assertEquals(News.NowOwner, asked(Live.Here(null), helping.copy(ownerId = "ana")))
    }

    @Test
    fun aRemovedEventOnlySaysThatOnce() {
        val removed = AboutEvent(drawn.copy(removed = true), picked)
        val rows = rows(removed, alert(AlertKind.EVENT_REMOVED), alert(AlertKind.CHOSEN, hoursAgo = 9), alert(AlertKind.MESSAGE, hoursAgo = 20))
        assertEquals(listOf(News.EventRemoved("Hello."), News.Message("Hello.")), rows.map { it.news })
        assertNull(rows.first().foil)
    }

    @Test
    fun anEventThatCannotBeOpenedStillHasItsName() {
        val row = rows(AboutEvent(event = null), alert(AlertKind.WAITING_LIST_INVITE)).single()
        assertEquals(News.InviteOver to "Learn to swim", row.news to row.eventName)
    }
}
