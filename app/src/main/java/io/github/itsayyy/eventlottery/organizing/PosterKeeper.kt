package io.github.itsayyy.eventlottery.organizing

import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Where a poster is kept: with an unfinished event on this phone, or with one that's already out. */
interface PosterKeeper {
    /** The poster it has right now, or null when it has none. */
    val current: Flow<Live<PlacedPoster?>>

    /** Whether other people can change it too, like an admin or a co-organizer. */
    val isShared: Boolean

    suspend fun save(poster: PlacedPoster): Saving

    /** Changes how the picture lies on the card, without sending it again. */
    suspend fun place(placement: PosterPlacement, corners: Boolean): Saving

    suspend fun remove(): Saving
}

/** The poster of an event that isn't out yet. It goes along when the event is created. */
class DraftPoster(private val draft: CreateEventViewModel) : PosterKeeper {
    override val current: Flow<Live<PlacedPoster?>> = draft.state.map { it.poster }.distinctUntilChanged().map { Live.Here(it) }
    override val isShared = false

    override suspend fun save(poster: PlacedPoster) = keep(poster)

    override suspend fun place(placement: PosterPlacement, corners: Boolean) =
        keep(draft.state.value.poster?.copy(placement = placement, corners = corners))

    override suspend fun remove() = keep(null)

    private fun keep(poster: PlacedPoster?): Saving {
        draft.setPoster(poster)
        return Saving.Done
    }
}

/** The poster of an event that's out. Every change is saved right away. */
class EventPoster(
    private val eventId: String,
    event: Flow<Live<Event?>>,
    saved: Flow<Live<Poster?>>,
    private val posters: PosterRepository,
) : PosterKeeper {
    /** The database only gives a poster to people when there is one, so it asks the event first. */
    @OptIn(ExperimentalCoroutinesApi::class)
    override val current: Flow<Live<PlacedPoster?>> =
        event.map { event -> event.map { it?.hasPoster == true } }.distinctUntilChanged().flatMapLatest { hasPoster ->
            when (hasPoster) {
                is Live.Here -> if (hasPoster.value) saved.map { poster -> poster.map { it?.placed() } } else flowOf(Live.Here(null))
                is Live.Failed -> flowOf(hasPoster)
                Live.Loading -> flowOf(Live.Loading)
            }
        }
    override val isShared = true

    override suspend fun save(poster: PlacedPoster) = posters.save(eventId, poster)

    override suspend fun place(placement: PosterPlacement, corners: Boolean) = posters.place(eventId, placement, corners)

    override suspend fun remove() = posters.remove(eventId)
}

private fun Poster.placed() = PlacedPoster(
    picture = PosterPicture(image.toBytes(), background),
    placement = PosterPlacement(zoom, x, y),
    corners = corners,
)
