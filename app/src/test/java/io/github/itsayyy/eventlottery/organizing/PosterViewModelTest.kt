package io.github.itsayyy.eventlottery.organizing

import android.graphics.Color
import android.net.Uri
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PosterViewModelTest {
    private val red = plainPoster(Color.RED)
    private val blue = plainPoster(Color.BLUE)
    private val photo = Uri.parse("content://photos/1")

    private fun PosterKeeper.model(open: suspend (Uri) -> PosterPicture? = { blue }) =
        PosterViewModel(this, event = flowOf(Live.Here(swimDraft.toEvent("olga", "Olga"))), open = open)

    private suspend fun PosterViewModel.until(check: (PosterState) -> Boolean) = state.first(check)

    private suspend inline fun <reified T : PosterStage> PosterViewModel.untilStage() = until { it.stage is T && !it.isBusy }.stage as T

    private suspend fun PosterViewModel.untilKept(isKept: Boolean) =
        until { (it.stage as? PosterStage.OnCard)?.isKept == isKept && !it.isBusy }.stage as PosterStage.OnCard

    @Test
    fun anEventWithoutAPosterStartsWithItsOwnCard() = runForReal {
        PretendKeeper().model().untilStage<PosterStage.None>()
    }

    @Test
    fun aPickedPictureFillsTheCardAndIsOnlySavedAfterUsingIt() = runForReal {
        val keeper = PretendKeeper()
        val model = keeper.model()
        model.untilStage<PosterStage.None>()
        model.pick(photo)

        val placing = model.untilKept(false)
        assertEquals(PosterPlacement(), placing.poster.placement)
        assertFalse(placing.poster.corners)
        assertNull(keeper.poster)

        model.use()

        model.untilKept(true)
        assertEquals(listOf("saved"), keeper.happened)
        assertEquals(1, model.state.value.timesUsed)
    }

    @Test
    fun pickingNothingChangesNothing() = runForReal {
        val model = PretendKeeper().model()
        model.untilStage<PosterStage.None>()
        model.pick(null)
        assertEquals(PosterStage.None, model.state.value.stage)
    }

    @Test
    fun goingBackWhileAPictureOpensStopsIt() = runForReal {
        val model = PretendKeeper().model(open = { awaitCancellation() })
        model.untilStage<PosterStage.None>()
        model.pick(photo)
        model.untilStage<PosterStage.Opening>()

        assertTrue(model.back())

        assertEquals(PosterStage.None, model.state.value.stage)
    }

    @Test
    fun aPictureThatWillNotOpenLeavesTheOldPosterAlone() = runForReal {
        val model = PretendKeeper(PlacedPoster(red)).model(open = { null })
        model.untilKept(true)
        model.pick(photo)
        model.untilStage<PosterStage.WontOpen>()

        assertTrue(model.back())

        assertTrue(model.untilKept(true).poster.picture.file.contentEquals(red.file))
    }

    @Test
    fun movingTheSamePictureDoesNotSendItAgain() = runForReal {
        val keeper = PretendKeeper(PlacedPoster(red))
        val model = keeper.model()
        model.untilKept(true)
        model.change()
        model.zoomTo(2f)
        model.move(right = 1f, down = -2f)
        model.setCorners(true)
        model.use()

        model.untilKept(true)
        assertEquals(listOf("placed"), keeper.happened)
        assertEquals(PosterPlacement(2f, 1f, -2f), keeper.poster!!.placement)
        assertTrue(keeper.poster!!.corners)
    }

    @Test
    fun aPosterInUseOnlyMovesAfterTappingChangeIt() = runForReal {
        val model = PretendKeeper(PlacedPoster(red)).model()
        model.untilKept(true)
        model.move(right = 0f, down = 0f, zoomBy = 2f)
        assertEquals(1f, (model.state.value.stage as PosterStage.OnCard).poster.placement.zoom)
    }

    @Test
    fun zoomingKeepsTheMiddleWhereItWas() = runForReal {
        val model = PretendKeeper().model()
        model.untilStage<PosterStage.None>()
        model.pick(photo)
        model.untilKept(false)
        model.zoomTo(2f)
        model.move(right = 3f, down = 4f)
        model.zoomTo(3f)
        assertEquals(PosterPlacement(3f, 4.5f, 6f), model.untilKept(false).poster.placement)
    }

    @Test
    fun zoomedAllTheWayOutThePosterIsInTheMiddle() = runForReal {
        val model = PretendKeeper().model()
        model.untilStage<PosterStage.None>()
        model.pick(photo)
        model.untilKept(false)
        model.zoomTo(2f)
        model.move(right = 3f, down = 4f)
        model.zoomTo(0f)
        val placing = model.untilKept(false)
        assertEquals(PosterPlacement(placing.smallestZoom), placing.poster.placement)
    }

    @Test
    fun turningTheCornersOnMakesRoomForThem() = runForReal {
        val model = PretendKeeper().model()
        model.untilStage<PosterStage.None>()
        model.pick(photo)
        val before = model.untilKept(false).smallestZoom
        model.setCorners(true)
        assertTrue(model.untilKept(false).smallestZoom < before)
    }

    @Test
    fun withoutAConnectionThePosterStaysOnThePage() = runForReal {
        val keeper = PretendKeeper()
        val model = keeper.model()
        model.untilStage<PosterStage.None>()
        model.pick(photo)
        model.untilKept(false)
        keeper.answer = Saving.Failed(Saving.Reason.NoConnection)
        model.use()

        assertEquals(Saving.Reason.NoConnection, model.until { it.whyNot != null }.whyNot)
        keeper.answer = Saving.Done
        model.use()

        assertNull(model.until { it.timesUsed == 1 }.whyNot)
        model.untilKept(true)
    }

    @Test
    fun aPosterThatSomeoneElseRemovedSaysSo() = runForReal {
        val keeper = PretendKeeper(PlacedPoster(red))
        val model = keeper.model()
        model.untilKept(true)
        keeper.current.value = Live.Here(null)
        model.untilStage<PosterStage.Gone>()
    }

    @Test
    fun movingAPosterThatWasJustRemovedSaysSoToo() = runForReal {
        val keeper = PretendKeeper(PlacedPoster(red))
        val model = keeper.model()
        model.untilKept(true)
        model.change()
        model.zoomTo(2f)
        keeper.answer = Saving.Failed(Saving.Reason.EventChanged)
        model.use()
        model.untilStage<PosterStage.Gone>()
    }

    @Test
    fun clearingADraftIsNotSomeoneElsesDoing() = runForReal {
        val keeper = PretendKeeper(PlacedPoster(red), isShared = false)
        val model = keeper.model()
        model.untilKept(true)
        keeper.current.value = Live.Here(null)
        model.untilStage<PosterStage.None>()
    }

    @Test
    fun removingAsksFirst() = runForReal {
        val keeper = PretendKeeper(PlacedPoster(red))
        val model = keeper.model()
        model.untilKept(true)
        model.askToRemove()
        assertEquals(PosterQuestion.Remove, model.state.value.question)
        assertEquals(emptyList<String>(), keeper.happened)

        model.remove()

        assertTrue(model.until { it.wasRemoved }.stage is PosterStage.None)
        assertNull(keeper.poster)

        // An unfinished event keeps this model, and its page can open again.
        assertFalse(model.back())
        assertFalse(model.state.value.wasRemoved)
    }

    @Test
    fun aPosterThatIsNotInUseYetAsksBeforeLeaving() = runForReal {
        val model = PretendKeeper().model()
        model.untilStage<PosterStage.None>()
        model.pick(photo)
        model.untilKept(false)

        assertTrue(model.back())
        assertEquals(PosterQuestion.UseItFirst, model.state.value.question)

        // There's no poster to go back to, so this leaves the page.
        assertFalse(model.discard())
        assertEquals(PosterStage.None, model.state.value.stage)
    }

    @Test
    fun leavingOutAChangeGoesBackToThePosterInUse() = runForReal {
        val model = PretendKeeper(PlacedPoster(red)).model()
        model.untilKept(true)
        model.change()
        model.zoomTo(2f)
        assertTrue(model.back())
        assertTrue(model.discard())
        assertEquals(1f, model.untilKept(true).poster.placement.zoom)
    }

    @Test
    fun nothingChangedMeansNothingToAsk() = runForReal {
        val model = PretendKeeper(PlacedPoster(red)).model()
        model.untilKept(true)
        model.change()
        assertTrue(model.back())
        assertNull(model.state.value.question)
        model.untilKept(true)
        assertFalse(model.back())
    }

    @Test
    fun aPosterThatWillNotLoadCanBeTriedAgain() = runForReal {
        val keeper = PretendKeeper()
        keeper.current.value = Live.Failed(Problem.NoConnection)
        val model = keeper.model()
        assertEquals(Problem.NoConnection, model.untilStage<PosterStage.Unreachable>().why)
        keeper.current.value = Live.Here(PlacedPoster(red))
        model.untilKept(true)
    }
}
