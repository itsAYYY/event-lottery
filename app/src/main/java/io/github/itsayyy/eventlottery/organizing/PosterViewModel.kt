package io.github.itsayyy.eventlottery.organizing

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.card.LARGEST_ZOOM
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.card.smallestZoom
import io.github.itsayyy.eventlottery.card.within
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.EventRepository as FindingEvents
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What's on the page under the title. */
sealed interface PosterStage {
    data object Loading : PosterStage

    /** The poster that the event has couldn't be loaded. */
    data class Unreachable(val why: Problem) : PosterStage

    /** No poster, so the event has its own card with a spade. */
    data object None : PosterStage

    /** A big photo takes a few seconds. */
    data object Opening : PosterStage

    data object WontOpen : PosterStage

    /** Someone else took it off while this page was open. */
    data object Gone : PosterStage

    data class OnCard(
        val poster: PlacedPoster,
        val image: ImageBitmap,
        /** The event has it like this. Otherwise it's still being placed. */
        val isKept: Boolean,
        /** It was just picked, so the event doesn't have this picture yet. */
        val isNew: Boolean = false,
    ) : PosterStage {
        val smallestZoom: Float get() = smallestZoom(image.width.toFloat(), image.height.toFloat(), poster.corners)
    }
}

enum class PosterQuestion {
    /** What they placed isn't on the event yet. */
    UseItFirst,
    Remove,
}

data class PosterState(
    val stage: PosterStage = PosterStage.Loading,
    /** Null for an event that isn't out yet. */
    val event: Event? = null,
    val isBusy: Boolean = false,
    /** Why the last change wasn't saved. Everything is still on the page. */
    val whyNot: Saving.Reason? = null,
    /** They just took the poster off. */
    val wasRemoved: Boolean = false,
    val question: PosterQuestion? = null,
    /** Goes up each time a poster is put on the event. */
    val timesUsed: Int = 0,
)

/** Picks a picture, places it on the card and gives it to the [keeper]. */
@OptIn(ExperimentalCoroutinesApi::class)
class PosterViewModel(
    private val keeper: PosterKeeper,
    event: Flow<Live<Event?>>,
    private val open: suspend (Uri) -> PosterPicture?,
) : ViewModel() {
    private val _state = MutableStateFlow(PosterState())
    val state: StateFlow<PosterState> = _state.asStateFlow()

    private val tries = MutableStateFlow(1)
    private var opening: Job? = null

    /** What the event has, and null when it has none. */
    private var kept: PosterStage.OnCard? = null

    /** What to go back to when a picture won't open. */
    private var beforeOpening: PosterStage = PosterStage.None

    init {
        viewModelScope.launch { tries.flatMapLatest { keeper.current }.collectLatest(::follow) }
        viewModelScope.launch { event.collect { found -> _state.update { it.copy(event = (found as? Live.Here)?.value ?: it.event) } } }
    }

    private suspend fun follow(current: Live<PlacedPoster?>) {
        when (current) {
            Live.Loading -> Unit
            is Live.Failed -> if (stage == PosterStage.Loading) show(PosterStage.Unreachable(current.why))
            is Live.Here -> {
                kept = current.value?.let { onCard(it) }
                val now = stage
                when {
                    // It's this phone's own change that's on its way.
                    _state.value.isBusy -> Unit
                    now is PosterStage.OnCard && now.isKept -> if (kept == null && keeper.isShared) show(PosterStage.Gone) else showKept()
                    now is PosterStage.Loading || now is PosterStage.Unreachable || now is PosterStage.None -> showKept()
                }
            }
        }
    }

    /** Null when the picture is broken, which looks the same as having none. */
    private suspend fun onCard(poster: PlacedPoster): PosterStage.OnCard? {
        val before = kept
        // The same picture comes back from the database after every change. It's only unpacked once.
        if (before != null && before.poster.picture.file.contentEquals(poster.picture.file)) {
            return before.copy(poster = poster.copy(picture = before.poster.picture))
        }
        return poster.picture.unpacked()?.let { PosterStage.OnCard(poster, it, isKept = true) }
    }

    /** Null when someone closed the phone's own page without picking anything. */
    fun pick(picture: Uri?) {
        if (picture == null || _state.value.isBusy) return
        if (stage != PosterStage.Opening && stage != PosterStage.WontOpen) beforeOpening = stage
        _state.update { it.copy(stage = PosterStage.Opening, whyNot = null, wasRemoved = false) }
        opening?.cancel()
        opening = viewModelScope.launch {
            val poster = open(picture)?.let { PlacedPoster(it) }
            val image = poster?.picture?.unpacked()
            show(if (image == null) PosterStage.WontOpen else PosterStage.OnCard(poster, image, isKept = false, isNew = true))
        }
    }

    /** Moves the poster by this many card units, and makes it [zoomBy] times as big. */
    fun move(right: Float, down: Float, zoomBy: Float = 1f) = place {
        val zoomed = if (zoomBy == 1f) poster.placement else zoomedTo(poster.placement.zoom * zoomBy)
        zoomed.copy(x = zoomed.x + right, y = zoomed.y + down)
    }

    fun zoomTo(zoom: Float) = place { zoomedTo(zoom) }

    /** Keeps the middle of the card where it is on the poster. Zoomed all the way out, the poster is in the middle. */
    private fun PosterStage.OnCard.zoomedTo(zoom: Float): PosterPlacement {
        val before = poster.placement
        val after = zoom.coerceIn(smallestZoom, LARGEST_ZOOM)
        if (after == smallestZoom) return PosterPlacement(after)
        return PosterPlacement(after, before.x * after / before.zoom, before.y * after / before.zoom)
    }

    private fun place(change: PosterStage.OnCard.() -> PosterPlacement) = edit { it.poster.copy(placement = it.change()) }

    fun setCorners(isOn: Boolean) = edit { it.poster.copy(corners = isOn) }

    private fun edit(change: (PosterStage.OnCard) -> PlacedPoster) = _state.update { state ->
        val now = state.stage as? PosterStage.OnCard
        if (now == null || now.isKept || state.isBusy) return@update state
        val changed = change(now)
        val within = changed.placement.within(now.image.width.toFloat(), now.image.height.toFloat(), changed.corners)
        state.copy(stage = now.copy(poster = changed.copy(placement = within)), whyNot = null)
    }

    /** Lets them move the poster that the event already has. */
    fun change() = _state.update { state ->
        val now = state.stage
        if (now is PosterStage.OnCard && !state.isBusy) state.copy(stage = now.copy(isKept = false), whyNot = null) else state
    }

    /** Puts what's on the page on the event. */
    fun use() {
        val placed = stage as? PosterStage.OnCard ?: return
        if (placed.isKept) return
        save({ if (placed.isNew) keeper.save(placed.poster) else keeper.place(placed.poster.placement, placed.poster.corners) }) { result ->
            when {
                result == Saving.Done -> {
                    kept = placed.copy(isKept = true, isNew = false)
                    _state.update { it.copy(timesUsed = it.timesUsed + 1) }
                    showKept()
                }
                !placed.isNew && result == Saving.Failed(Saving.Reason.EventChanged) -> {
                    kept = null
                    _state.update { it.copy(whyNot = null) }
                    show(PosterStage.Gone)
                }
            }
        }
    }

    fun askToRemove() = _state.update { it.copy(question = PosterQuestion.Remove) }

    fun remove() = save({ keeper.remove() }) { result ->
        if (result == Saving.Done) {
            kept = null
            showKept()
            _state.update { it.copy(wasRemoved = true) }
        }
    }

    private fun save(change: suspend () -> Saving, afterwards: (Saving) -> Unit) {
        if (_state.value.isBusy) return
        _state.update { it.copy(isBusy = true, whyNot = null, question = null) }
        viewModelScope.launch {
            val result = change()
            _state.update { it.copy(isBusy = false, whyNot = (result as? Saving.Failed)?.why) }
            afterwards(result)
        }
    }

    /** Goes one step back. False when that means leaving the page. */
    fun back(): Boolean {
        val now = stage
        when {
            // It's on its way, so there's nothing to go back to yet.
            _state.value.isBusy -> Unit
            now == PosterStage.Opening || now == PosterStage.WontOpen -> {
                opening?.cancel()
                show(beforeOpening)
            }
            now is PosterStage.OnCard && !now.isKept -> when {
                now.isNew || now.poster != kept?.poster -> _state.update { it.copy(question = PosterQuestion.UseItFirst) }
                else -> showKept()
            }
            else -> {
                // They've read what happened, so the page doesn't say it again when they come back to it.
                _state.update { it.copy(wasRemoved = false, whyNot = null) }
                return false
            }
        }
        return true
    }

    fun closeQuestion() = _state.update { it.copy(question = null) }

    /** Leaves out what they were placing. False when the event has no poster, so there's nothing to stay for. */
    fun discard(): Boolean {
        _state.update { it.copy(question = null, whyNot = null) }
        showKept()
        return kept != null
    }

    fun tryAgain() {
        show(PosterStage.Loading)
        tries.value++
    }

    private val stage: PosterStage get() = _state.value.stage

    private fun show(stage: PosterStage) = _state.update { it.copy(stage = stage) }

    private fun showKept() = show(kept ?: PosterStage.None)

    companion object {
        fun forDraft(draft: CreateEventViewModel) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                PosterViewModel(DraftPoster(draft), event = flowOf(Live.Loading), open = PosterReader(app.contentResolver)::read)
            }
        }

        fun forEvent(eventId: String) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val database = app.dependencies.database
                val found = FindingEvents(database)
                PosterViewModel(
                    keeper = EventPoster(eventId, found.event(eventId), found.poster(eventId), PosterRepository(database)),
                    event = found.event(eventId),
                    open = PosterReader(app.contentResolver)::read,
                )
            }
        }
    }
}
