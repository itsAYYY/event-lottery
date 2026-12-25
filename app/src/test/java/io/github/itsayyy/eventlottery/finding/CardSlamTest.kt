package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.card.rememberCardLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CardSlamTest {
    @get:Rule
    val compose = createComposeRule()

    private var foil by mutableStateOf<FoilWord?>(null)
    private lateinit var state: SlamState

    /** A card that's about to be joined, on a clock that only moves when the test says so. */
    private fun showCard() {
        compose.setContent { state = rememberSlamState(foil, rememberCardLight(), chooseSlam = { Slam.Big }, beforeSlam = {}) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun changeTo(newFoil: FoilWord?, thenWait: Long) {
        foil = newFoil
        // With the clock stopped, Compose doesn't look for changes by itself.
        Snapshot.sendApplyNotifications()
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        compose.mainClock.advanceTimeBy(thenWait)
    }

    @Test
    fun theFrontHasChangedBeforeTheCardHits() {
        showCard()
        changeTo(FoilWord.InDraw, thenWait = 0)
        assertNull(state.foil)
        compose.mainClock.advanceTimeBy(450)
        assertEquals(FoilWord.InDraw, state.foil)
        assertFalse(state.hasBurst)
    }

    @Test
    fun undoingHalfwayPutsTheCardBackDown() {
        showCard()
        changeTo(FoilWord.InDraw, thenWait = 0)
        assertNull(state.foil)
        changeTo(null, thenWait = 50)
        assertNull(state.foil)
        assertEquals(poseAt(0f, Slam.Big), state.pose)
    }

    @Test
    fun undoingRightAfterTheHitClearsWhatFlewOff() {
        showCard()
        changeTo(FoilWord.InDraw, thenWait = 700)
        assertTrue(state.hasBurst)
        changeTo(null, thenWait = 50)
        assertFalse(state.hasBurst)
    }

    @Test
    fun beingPickedChangesTheCardQuietly() {
        foil = FoilWord.InDraw
        showCard()
        changeTo(FoilWord.Picked, thenWait = 50)
        assertEquals(FoilWord.Picked, state.foil)
        assertEquals(poseAt(0f, Slam.Big), state.pose)
    }

    private fun moments(slam: Slam) = (0..100).map { poseAt(it / 100f, slam) }

    @Test
    fun everySlamStartsAndEndsWhereTheCardLies() {
        assertEquals(Pose(down = 0f, scale = 1f, spin = 0f, lean = 0f), poseAt(0f, Slam.Big))
        assertEquals(Pose(down = 0f, scale = 1f, spin = 360f, lean = 0f), poseAt(1f, Slam.Big))
        assertEquals(Pose(down = 0f, scale = 1f, spin = 720f, lean = 0f), poseAt(1f, Slam.Grand))
    }

    @Test
    fun theBackShowsHalfwaySoTheFrontCanChangeUnseen() {
        assertTrue(moments(Slam.Big).any { it.showsBack })
        assertTrue(moments(Slam.Grand).any { it.showsBack })
    }

    @Test
    fun theCardHitsTheTableFaceUpAndSquashed() {
        val hit = poseAt(0.84f, Slam.Big)
        assertFalse(hit.showsBack)
        assertEquals(0.945f, hit.scale, 0.001f)
    }
}
