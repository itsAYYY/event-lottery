package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val dueSoon: Instant = noon + Duration.ofHours(23)
private val due: Instant = noon + Duration.ofDays(3)

private fun event(id: String, name: String, owner: String = "Riverside Rec Centre") =
    openEvent(id).copy(name = name, ownerName = owner, waitingCount = 48, startsAt = (noon + Duration.ofDays(12)).saved())

private fun row(event: Event, news: News, hoursAgo: Long, foil: FoilWord? = null, isNew: Boolean = false) =
    AlertRow("${event.id} ${news::class.simpleName}", news, event.id, event.name, event, foil, noon - Duration.ofHours(hoursAgo), isNew)

private fun suggestion(nudge: Nudge) = nudge.asRow(ZoneOffset.UTC)

private val garden = event("garden", "Balcony garden")
private val club = event("club", "Chess club", owner = "Priya Raman")
private val swap = event("swap", "Book swap")
private val supper = event("supper", "Supper club", owner = "Maya Chen")
private val games = event("games", "Board game night")
private val film = event("film", "Beginner watercolour workshop", owner = "Oak Hall")

val exampleWaiting = listOf(
    row(garden, News.ResultReady(due, isHurrying = false), hoursAgo = 0, isNew = true),
    row(club, News.Invited(byOwner = true), hoursAgo = 1, isNew = true),
    row(swap, News.AskedToHelp(HelpResult.LeavesDraw), hoursAgo = 3, FoilWord.InDraw),
    row(supper, News.AskedToTakeOver(dueSoon), hoursAgo = 5),
    row(film, News.Picked(dueSoon, isHurrying = true), hoursAgo = 20, FoilWord.Picked, isNew = true),
)
val exampleSuggestions = listOf(
    suggestion(Nudge.DrawNames(games, people = 48)),
    suggestion(Nudge.Tomorrow(film, going = 18, LocalDate.of(2027, 1, 9))),
    suggestion(Nudge.NotAnswered(swap, people = 3, deadline = dueSoon)),
)
val exampleEarlier = listOf(
    row(club, News.InDraw, hoursAgo = 26, FoilWord.InDraw),
    row(garden, News.Going, hoursAgo = 30, FoilWord.Going),
    row(swap, News.NotPicked, hoursAgo = 50, FoilWord.InDraw),
    row(supper, News.SaidNo(toHelping = true, canUndo = true), hoursAgo = 60),
    row(games, News.Message("We're meeting at the south gate, because the north one is locked."), hoursAgo = 70),
    row(film, News.EventRemoved("The room flooded. Sorry, everyone."), hoursAgo = 96),
    row(swap, News.InviteOver, hoursAgo = 120).copy(event = null),
)

/** A list with every kind of news in it, about events with short and long names. */
val exampleAlerts = AlertsList(exampleWaiting, exampleSuggestions, exampleEarlier)
