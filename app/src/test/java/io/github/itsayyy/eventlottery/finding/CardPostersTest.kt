package io.github.itsayyy.eventlottery.finding

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import com.google.firebase.firestore.Blob
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.data.Poster
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CardPostersTest {
    private val file = ByteArrayOutputStream().also {
        Bitmap.createBitmap(1200, 2400, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private suspend fun TestScope.unpacked(poster: Poster?, sharpness: PosterSharpness): CardPicture.Poster? {
        val posters = CardPosters({ flowOf(Live.Here(poster)) }, backgroundScope, StandardTestDispatcher(testScheduler))
        return (posters.of("swim", sharpness).first { it is Live.Here } as Live.Here).value
    }

    @Test
    fun aPosterIsPlacedLikeTheOrganizerWantedIt() = runTest {
        val poster = Poster("swim", Blob.fromBytes(file), zoom = 1.5f, x = 2f, y = -3f, background = "#E8502A", corners = true)
        val picture = unpacked(poster, PosterSharpness.BigCard)!!
        assertEquals(PosterPlacement(1.5f, 2f, -3f), picture.placement)
        assertEquals(Color(0xFFE8502A), picture.background)
        assertEquals(true, picture.corners)
    }

    @Test
    fun aSmallCardGetsASmallerPicture() = runTest {
        val poster = Poster("swim", Blob.fromBytes(file))
        assertEquals(1200, unpacked(poster, PosterSharpness.BigCard)!!.image.height)
        assertEquals(600, unpacked(poster, PosterSharpness.SmallCard)!!.image.height)
    }

    @Test
    fun noPosterAndOneThatCannotBeReadAreBothNull() = runTest {
        assertEquals(null, unpacked(null, PosterSharpness.BigCard))
        assertEquals(null, unpacked(Poster("swim", Blob.fromBytes(byteArrayOf(1, 2, 3))), PosterSharpness.BigCard))
    }

    @Test
    fun aPictureIsNeverSmallerThanItsCardNeeds() {
        assertEquals(1, shrinkingFor(longestSide = 1999, needed = 1000))
        assertEquals(2, shrinkingFor(longestSide = 2000, needed = 1000))
        assertEquals(4, shrinkingFor(longestSide = 2400, needed = 500))
        assertEquals(1, shrinkingFor(longestSide = 100, needed = 500))
    }
}
