package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PosterRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val swim = swimDraft.toEvent("olga", "Olga")
    private val sunset = PosterPicture(byteArrayOf(1, 2, 3), "#E8502A")

    private fun PretendFirebase.Phone.posters() = PosterRepository(database)

    private suspend fun PretendFirebase.Phone.savedPoster(): Poster? = database.posters.document("swim").get().await().toObject<Poster>()

    private suspend fun PretendFirebase.Phone.savedEvent(): Event? = database.events.document("swim").get().await().toObject<Event>()

    @Test
    fun aNewPosterIsSavedAndTheEventKnows() = runForReal {
        firebase.given("events/swim", swim)
        val phone = firebase.phoneOf("olga")
        val placed = PlacedPoster(sunset, PosterPlacement(zoom = 1.5f, x = 2.25f, y = -3f), corners = true)

        assertEquals(Saving.Done, phone.posters().save("swim", placed))

        val saved = phone.savedPoster()!!
        assertNotNull(saved.updatedAt)
        assertArrayEquals(sunset.file, saved.image.toBytes())
        assertEquals(PosterPlacement(1.5f, 2.25f, -3f), PosterPlacement(saved.zoom, saved.x, saved.y))
        assertEquals("#E8502A" to true, saved.background to saved.corners)
        assertEquals(true, phone.savedEvent()?.hasPoster)
    }

    @Test
    fun theBiggestPosterTheAppMakesIsAccepted() = runForReal {
        firebase.given("events/swim", swim)
        val biggest = PosterPicture(ByteArray(LARGEST_POSTER), "#FFFFFF")
        assertEquals(Saving.Done, firebase.phoneOf("olga").posters().save("swim", PlacedPoster(biggest)))
    }

    @Test
    fun aNewEventAndItsPosterAreSavedTogether() = runForReal {
        firebase.given("users/olga", olga)
        val phone = firebase.phoneOf("olga")

        assertEquals(Saving.Done, EventRepository(phone.database, phone.account).create("swim", swimDraft, PlacedPoster(sunset)))

        assertEquals(true, phone.savedEvent()?.hasPoster)
        assertArrayEquals(sunset.file, phone.savedPoster()?.image?.toBytes())
    }

    @Test
    fun onlyOrganizersCanAddOne() = runForReal {
        firebase.given("events/swim", swim)
        val phone = firebase.phoneOf("ana")
        assertEquals(Saving.Failed(Saving.Reason.SomethingElse), phone.posters().save("swim", PlacedPoster(sunset)))
        assertNull(phone.savedPoster())
    }

    @Test
    fun aRemovedEventGetsNoPoster() = runForReal {
        firebase.given("events/swim", swim.copy(removed = true))
        val answer = firebase.phoneOf("olga").posters().save("swim", PlacedPoster(sunset))
        assertEquals(Saving.Failed(Saving.Reason.EventChanged), answer)
    }
}
