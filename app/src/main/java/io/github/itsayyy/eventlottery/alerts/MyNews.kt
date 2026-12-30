package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.EventRepository
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.organizing.HandoverRepository
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold

/** Follows someone's alerts together with everything that says how they stand by now. */
@OptIn(ExperimentalCoroutinesApi::class)
class MyNews(
    private val me: Flow<String>,
    private val alerts: Flow<Live<List<Alert>>>,
    private val entries: Flow<Live<List<Entry>>>,
    private val invites: Flow<Live<List<Invite>>>,
    private val eventWithId: (String) -> Flow<Live<Event?>>,
    private val handoverOf: (eventId: String) -> Flow<Live<Handover?>>,
    private val minutes: Flow<Instant>,
) {
    constructor(database: Database, account: PhoneAccount, clock: Clock = Clock.systemUTC()) : this(
        me = account.userId,
        alerts = AlertRepository(database, account).myAlerts(),
        entries = EntryRepository(database, account).myEntries(),
        invites = MyInviteRepository(database, account).myInvites(),
        eventWithId = EventRepository(database)::event,
        handoverOf = HandoverRepository(database, account)::handover,
        minutes = clock.minutes(),
    )

    private data class Mine(
        val me: String,
        val alerts: Live<List<Alert>>,
        val entries: Live<List<Entry>>,
        val invites: Live<List<Invite>>,
    )

    /** The newest first. */
    fun rows(): Flow<Live<List<AlertRow>>> {
        val events = follow(alerts.idsOf { it.map(Alert::eventId) }, eventWithId)
        val handovers = follow(alerts.idsOf { all -> all.filter { it.kind == AlertKind.HANDOVER }.map(Alert::eventId) }, handoverOf)
        return combine(combine(me, alerts, entries, invites, ::Mine), events, handovers, minutes, ::rowsOf)
            // A new alert brings an event that still has to load. The list that's already there stays until then.
            .runningFold<_, Live<List<AlertRow>>>(Live.Loading) { shown, next -> if (next == Live.Loading) shown else next }
            .distinctUntilChanged()
    }

    private fun Flow<Live<List<Alert>>>.idsOf(ids: (List<Alert>) -> List<String>): Flow<Set<String>> =
        map { ids((it as? Live.Here)?.value.orEmpty()).toSet() }.distinctUntilChanged()

    private fun <T> follow(ids: Flow<Set<String>>, one: (String) -> Flow<Live<T>>): Flow<Map<String, Live<T>>> =
        ids.flatMapLatest { all ->
            if (all.isEmpty()) flowOf(emptyMap()) else combine(all.map { id -> one(id).map { id to it } }) { it.toMap() }
        }

    private fun rowsOf(
        mine: Mine,
        events: Map<String, Live<Event?>>,
        handovers: Map<String, Live<Handover?>>,
        now: Instant,
    ): Live<List<AlertRow>> {
        val alerts = mine.alerts as? Live.Here ?: return if (mine.alerts is Live.Failed) mine.alerts else Live.Loading
        val found = alerts.value.map { events[it.eventId] ?: Live.Loading }
        // Without all of it, an alert could say something that isn't true any more.
        val needed = found + mine.entries + mine.invites +
            alerts.value.filter { it.kind == AlertKind.HANDOVER }.map { handovers[it.eventId] ?: Live.Loading }
        if (Live.Loading in needed) return Live.Loading

        // Someone without invites who is offline has nothing saved, and that looks the same as not knowing.
        val entries = (mine.entries as? Live.Here)?.value.orEmpty().associateBy { it.eventId }
        val invites = (mine.invites as? Live.Here)?.value.orEmpty().associateBy { it.eventId }
        val about = events.mapValues { (eventId, event) ->
            AboutEvent(
                event = (event as? Live.Here)?.value,
                entry = entries[eventId],
                invite = invites[eventId],
                knowsInvites = mine.invites is Live.Here,
                handover = handovers[eventId] ?: Live.Here(null),
            )
        }
        val isOld = alerts.isOld || found.any { it is Live.Here && it.isOld }
        return Live.Here(rowsFor(alerts.value, about, mine.me, now), isOld)
    }
}
