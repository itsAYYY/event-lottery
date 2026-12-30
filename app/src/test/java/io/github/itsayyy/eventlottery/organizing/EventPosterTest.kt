package io.github.itsayyy.eventlottery.organizing

import android.graphics.Color
import android.net.Uri
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.finding.EventRepository as FindingEvents
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertArrayEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The poster page with the real database and its rules. */
@RunWith(RobolectricTestRunner::class)
class EventPosterTest {
    @get:Rule
    val firebase = PretendFirebase()

    @Before
    fun anEventWithoutAPoster() {
        firebase.given("events/swim", swimDraft.toEvent("olga", "Olga"))
        firebase.given("users/olga", olga)
    }

    private fun PretendFirebase.Phone.model(picture: PosterPicture): PosterViewModel {
        val found = FindingEvents(database)
        return PosterViewModel(
            keeper = EventPoster("swim", found.event("swim"), found.poster("swim"), PosterRepository(database)),
            event = found.event("swim"),
            open = { picture },
        )
    }

    private suspend fun PosterViewModel.untilKept(isKept: Boolean) =
        state.first { (it.stage as? PosterStage.OnCard)?.isKept == isKept && !it.isBusy }.stage as PosterStage.OnCard

    @Test
    fun aPosterIsAddedMovedAndRemoved() = runForReal {
        val picture = plainPoster(Color.RED)
        val phone = firebase.phoneOf("olga")
        val model = phone.model(picture)
        model.state.first { it.stage == PosterStage.None }
        model.pick(Uri.parse("content://photos/1"))
        model.untilKept(false)
        model.use()
        model.untilKept(true)

        // Someone who opens the page later sees the same poster.
        val later = phone.model(picture)
        assertArrayEquals(picture.file, later.untilKept(true).poster.picture.file)

        later.change()
        later.zoomTo(2f)
        later.use()
        later.state.first { it.timesUsed == 1 }

        // The first page was still open, and follows along.
        model.state.first { (it.stage as? PosterStage.OnCard)?.poster?.placement?.zoom == 2f }

        later.remove()
        later.state.first { it.stage == PosterStage.None }
        model.state.first { it.stage == PosterStage.Gone }
    }
}
