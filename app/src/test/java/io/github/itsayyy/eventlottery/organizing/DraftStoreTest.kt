package io.github.itsayyy.eventlottery.organizing

import io.github.itsayyy.eventlottery.card.PosterPlacement
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DraftStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val drafts by lazy { DraftStore(folder.root, Dispatchers.Unconfined) }
    private val chess = KeptDraft(
        eventId = "chess",
        form = EventForm(name = "Chess night", date = LocalDate.of(2027, 1, 28), time = LocalTime.of(19, 0), hasLimit = true, limit = "4"),
        step = FormStep.WhoGetsIn,
    )

    @Test
    fun aKeptDraftComesBackAsItWas() = runTest {
        drafts.keep("olga", chess)
        assertEquals(chess, drafts.read("olga"))
    }

    @Test
    fun theLastOneKeptWins() = runTest {
        drafts.keep("olga", chess)
        drafts.keep("olga", chess.copy(step = FormStep.Extras))
        assertEquals(FormStep.Extras, drafts.read("olga")?.step)
    }

    @Test
    fun nobodySeesSomeoneElsesDraft() = runTest {
        drafts.keep("olga", chess)
        assertNull(drafts.read("ana"))
    }

    @Test
    fun aForgottenDraftIsGone() = runTest {
        drafts.keep("olga", chess)
        drafts.forget("olga")
        assertNull(drafts.read("olga"))
    }

    private val sunset = PlacedPoster(PosterPicture(byteArrayOf(1, 2, 3), "#E8502A"), PosterPlacement(2f, 1.5f, -4f), corners = true)

    private val picture get() = File(folder.root, "event-draft-olga.webp")

    private fun assertSamePoster(expected: PlacedPoster, actual: PlacedPoster?) {
        assertArrayEquals(expected.picture.file, actual?.picture?.file)
        assertEquals(expected.picture.mainColor, actual?.picture?.mainColor)
        assertEquals(expected.placement to expected.corners, actual?.placement to actual?.corners)
    }

    @Test
    fun thePosterComesBackToo() = runTest {
        drafts.keep("olga", chess.copy(poster = sunset))
        assertSamePoster(sunset, DraftStore(folder.root, Dispatchers.Unconfined).read("olga")?.poster)
    }

    @Test
    fun movingThePosterOrTypingDoesNotWriteThePictureAgain() = runTest {
        drafts.keep("olga", chess.copy(poster = sunset))
        picture.writeBytes(byteArrayOf(9))
        val moved = sunset.copy(placement = PosterPlacement(3f, 0f, 0f))
        drafts.keep("olga", chess.copy(step = FormStep.Extras, poster = moved))

        assertArrayEquals(byteArrayOf(9), picture.readBytes())
        assertEquals(moved.placement, drafts.read("olga")?.poster?.placement)
    }

    @Test
    fun aNewPictureTakesThePlaceOfTheOldOne() = runTest {
        drafts.keep("olga", chess.copy(poster = sunset))
        val pool = PlacedPoster(PosterPicture(byteArrayOf(4, 5), "#1E3FAE"))
        drafts.keep("olga", chess.copy(poster = pool))
        assertSamePoster(pool, drafts.read("olga")?.poster)
    }

    @Test
    fun aRemovedPosterLeavesNothingBehind() = runTest {
        drafts.keep("olga", chess.copy(poster = sunset))
        drafts.keep("olga", chess)
        assertNull(drafts.read("olga")?.poster)
        assertFalse(picture.exists())

        drafts.keep("olga", chess.copy(poster = sunset))
        assertSamePoster(sunset, drafts.read("olga")?.poster)
        drafts.forget("olga")
        assertFalse(picture.exists())
    }

    @Test
    fun aDraftWithoutItsPictureIsStillWorthKeeping() = runTest {
        drafts.keep("olga", chess.copy(poster = sunset))
        picture.delete()
        assertEquals(chess, drafts.read("olga"))
    }

    @Test
    fun aDraftThatCannotBeReadIsLikeHavingNone() = runTest {
        File(folder.root, "event-draft-olga.json").writeText("{ not a draft")
        assertNull(drafts.read("olga"))
    }
}
