package io.github.itsayyy.eventlottery.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.agoText
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.EventRow
import io.github.itsayyy.eventlottery.parts.ListPage
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.NumberTab
import io.github.itsayyy.eventlottery.parts.NumberTabs
import io.github.itsayyy.eventlottery.parts.PageSides
import io.github.itsayyy.eventlottery.parts.PersonRow
import io.github.itsayyy.eventlottery.parts.WithEnd
import io.github.itsayyy.eventlottery.parts.breakableEmail
import io.github.itsayyy.eventlottery.parts.faceOf
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant

class AdminTaps(
    val onBack: () -> Unit,
    val onOpen: (AdminList) -> Unit,
    val onRemove: (AdminLine) -> Unit,
    val onMore: () -> Unit,
    val onTryAgain: () -> Unit,
)

/** What a line needs besides itself. It's only looked up for the lines on the screen. */
class AdminLookups(
    val poster: @Composable (eventId: String) -> Live<Poster?>,
    /** Empty as long as it isn't known. */
    val eventName: @Composable (eventId: String) -> String,
    /** How many events come down with this person. */
    val eventsRunBy: @Composable (userId: String) -> Int,
)

/** Everything in the app, in five lists. Admins can take things down, and only read the messages. */
@Composable
fun AdminPage(state: AdminState, now: Instant, lookups: AdminLookups, taps: AdminTaps) {
    // Each list remembers how far someone scrolled.
    val places = AdminList.entries.associateWith { rememberLazyListState() }
    val columns = columnsForPosters()
    ListPage(stringResource(R.string.admin_title), taps.onBack, list = places.getValue(state.open)) {
        item(key = "tabs") {
            NumberTabs(
                AdminList.entries.map { NumberTab(stringResource(it.title), state.numbers[it]) },
                AdminList.entries.indexOf(state.open),
                onSelect = { taps.onOpen(AdminList.entries[it]) },
            )
        }
        val lines = state.lines
        when {
            lines !is Live.Here -> item(key = "nothing") { NotHereYet(lines, stringResource(R.string.admin_what), taps.onTryAgain) }
            lines.value.isEmpty() -> item(key = "nothing") {
                val details = if (state.open == AdminList.People) R.string.admin_no_people_details else R.string.admin_new_first
                NothingHere(stringResource(state.open.whenEmpty), stringResource(details))
            }
            else -> {
                if (lines.isOld) item(key = "old") { Notice(stringResource(R.string.admin_old), Modifier.padding(top = 16.dp)) }
                if (state.open == AdminList.Messages) item(key = "read only") { Quiet(stringResource(R.string.admin_read_only), Modifier.padding(top = 16.dp)) }
                if (state.open == AdminList.Posters) {
                    posters(lines.value.filterIsInstance<AdminLine.OfPoster>().chunked(columns), columns, state, lookups, taps)
                } else {
                    items(lines.value, key = { it.key }) { line ->
                        Column {
                            LineOf(line, state, now, lookups, taps)
                            Line()
                        }
                    }
                }
                if (state.hasMore) {
                    item(key = "more") {
                        LaunchedEffect(lines.value.size) { taps.onMore() }
                        Quiet(stringResource(R.string.admin_more), Modifier.fillMaxWidth().padding(vertical = 20.dp), TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun LineOf(line: AdminLine, state: AdminState, now: Instant, lookups: AdminLookups, taps: AdminTaps) {
    val remove: @Composable () -> Unit = { RemoveButton(line, state, taps) }
    when (line) {
        is AdminLine.OfEvent -> EventLine(line.event, lookups, remove)
        is AdminLine.OfPerson -> {
            val (userId, profile) = line.member
            val runs = lookups.eventsRunBy(userId)
            val isMe = userId == state.me
            PersonRow(
                name = profile.name,
                details = listOfNotNull(breakableEmail(profile.email), profile.phone, if (isMe) stringResource(R.string.admin_you) else null),
                important = if (runs > 0) pluralStringResource(R.plurals.admin_runs, runs, numberText(runs)) else null,
                // Deleting their own profile asks what happens to their events, so that goes through Profile.
                end = remove.takeUnless { isMe },
            )
        }
        is AdminLine.OfComment -> {
            val comment = line.posted.comment
            Said(comment.authorName, comment.createdAt, now, comment.text) {
                val name = lookups.eventName(line.posted.eventId)
                WithEnd(remove, underneathFrom = 0.dp) { Quiet(if (name.isEmpty()) "" else stringResource(R.string.admin_on, name)) }
            }
        }
        is AdminLine.OfMessage -> {
            val message = line.message
            Said(message.senderName, message.sentAt, now, message.text) { Quiet(message.audienceText()) }
        }
        is AdminLine.OfPoster -> Unit
    }
}

@Composable
private fun EventLine(event: Event, lookups: AdminLookups, remove: @Composable () -> Unit) {
    val poster = if (event.hasPoster) (lookups.poster(event.id) as? Live.Here)?.value else null
    EventRow(faceOf(event, poster), isGone = event.removed, end = remove.takeUnless { event.removed }) {
        val waiting = pluralStringResource(R.plurals.admin_waiting, event.waitingCount, numberText(event.waitingCount))
        Text(event.name, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.admin_by, event.ownerName), color = Lottery.colors.quietText, style = MaterialTheme.typography.bodyLarge)
        Text(
            when {
                event.removed -> stringResource(R.string.admin_is_removed)
                event.inviteOnly -> stringResource(R.string.admin_private, waiting)
                else -> waiting
            },
            color = Lottery.colors.quietText,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** Something someone wrote, with who and when above it, and what it belongs to under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Said(who: String, at: Timestamp?, now: Instant, text: String, under: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(who, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium)
            // Null for a moment, until the server fills it in.
            Quiet(at?.toDate()?.toInstant()?.agoText(now).orEmpty(), Modifier.alignByBaseline())
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
        under()
    }
}

@Composable
private fun AlertLogLine.audienceText() = pluralStringResource(R.plurals.admin_sent_to, recipients, numberText(recipients), eventName)

private fun LazyListScope.posters(rows: List<List<AdminLine.OfPoster>>, columns: Int, state: AdminState, lookups: AdminLookups, taps: AdminTaps) {
    items(rows, key = { row -> row.first().key }) { row ->
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 18.dp)) {
            val width = (maxWidth - GAP * (columns - 1)) / columns
            Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                row.forEach { line ->
                    Column(Modifier.width(width), Arrangement.spacedBy(8.dp)) {
                        PosterCard(line.event, lookups.poster(line.event.id), width)
                        Text(line.event.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        RemoveButton(line, state, taps, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/** Face down until the poster is here. */
@Composable
private fun PosterCard(event: Event, poster: Live<Poster?>, width: Dp) {
    if (poster == Live.Loading) CardBack(width) else EventCard(faceOf(event, (poster as? Live.Here)?.value, width = width), width)
}

/** Three next to each other, or two when the button wouldn't fit under a card. */
@Composable
private fun columnsForPosters(): Int {
    val density = LocalDensity.current
    val screen = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val room = (screen - PageSides * 2 - GAP * 2) / 3
    return if (room >= NARROWEST * density.fontScale.coerceAtLeast(1f)) 3 else 2
}

private val GAP = 13.dp
private val NARROWEST = 92.dp

/** It fades while it's busy. Other words would be wider, and then the whole line jumps. */
@Composable
private fun RemoveButton(line: AdminLine, state: AdminState, taps: AdminTaps, modifier: Modifier = Modifier) {
    val isBusy = line.key in state.busy
    // Otherwise a screen reader would only hear "Remove" again and again.
    val what = line.removeText()
    val now = stringResource(R.string.button_working)
    PageButton(
        stringResource(R.string.admin_remove),
        ButtonLook.BlueOutline,
        { taps.onRemove(line) },
        modifier.alpha(if (isBusy) 0.45f else 1f).semantics {
            contentDescription = what
            if (isBusy) stateDescription = now
        },
        enabled = !isBusy,
    )
}

/** Like "Remove Learn to swim". */
@Composable
private fun AdminLine.removeText(): String = when (this) {
    is AdminLine.OfEvent -> stringResource(R.string.admin_remove_this, event.name)
    is AdminLine.OfPerson -> stringResource(R.string.admin_remove_this, member.profile.name)
    is AdminLine.OfPoster -> stringResource(R.string.admin_remove_poster, event.name)
    is AdminLine.OfComment -> stringResource(R.string.admin_remove_comment, posted.comment.authorName)
    is AdminLine.OfMessage -> ""
}

@Composable
internal fun RemoveQuestion.asAsk() = Ask(
    title = stringResource(R.string.admin_question, line.removeText()),
    details = when (line) {
        is AdminLine.OfEvent -> {
            val joined = line.event.waitingCount + line.event.takenSpots
            if (joined == 0) stringResource(R.string.admin_event_empty) else pluralStringResource(R.plurals.admin_event_joined, joined, numberText(joined))
        }
        is AdminLine.OfPerson -> listOfNotNull(
            if (events.isEmpty()) null else pluralStringResource(R.plurals.admin_person_events, events.size, numberText(events.size), namesOf(events)),
            stringResource(R.string.admin_person_details),
        ).joinToString(" ")
        is AdminLine.OfPoster -> stringResource(R.string.admin_poster_details)
        is AdminLine.OfComment -> stringResource(R.string.admin_comment_details)
        is AdminLine.OfMessage -> ""
    },
    yes = stringResource(R.string.admin_remove),
    no = stringResource(if (line is AdminLine.OfPerson) R.string.admin_keep_them else R.string.admin_keep),
    look = ButtonLook.Dark,
)

/** All of them up to three, and otherwise like "Pottery class, Open mic and 5 more". */
@Composable
private fun namesOf(events: List<String>): String {
    if (events.size == 1) return events.single()
    val isLong = events.size > 3
    val named = if (isLong) events.take(2) else events.dropLast(1)
    val last = if (isLong) stringResource(R.string.admin_more_events, numberText(events.size - 2)) else events.last()
    return stringResource(R.string.and_two, named.joinToString(), last)
}

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(text, modifier, color = Lottery.colors.quietText, style = MaterialTheme.typography.bodySmall, textAlign = align)

private val AdminList.title: Int
    get() = when (this) {
        AdminList.Events -> R.string.admin_events
        AdminList.People -> R.string.admin_people
        AdminList.Posters -> R.string.admin_posters
        AdminList.Comments -> R.string.admin_comments
        AdminList.Messages -> R.string.admin_messages
    }

private val AdminList.whenEmpty: Int
    get() = when (this) {
        AdminList.Events -> R.string.admin_no_events
        AdminList.People -> R.string.admin_no_people
        AdminList.Posters -> R.string.admin_no_posters
        AdminList.Comments -> R.string.admin_no_comments
        AdminList.Messages -> R.string.admin_no_messages
    }
