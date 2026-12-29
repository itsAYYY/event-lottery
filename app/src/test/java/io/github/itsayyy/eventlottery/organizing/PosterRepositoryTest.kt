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
    fun aNewPictureTakesThePlaceOfTheOldOne() = runForReal {
        firebase.given("events/swim", swim)
        val phone = firebase.phoneOf("olga")
        phone.posters().save("swim", PlacedPoster(sunset, corners = true))

        val pool = PosterPicture(byteArrayOf(4, 5), "#1E3FAE")
        assertEquals(Saving.Done, phone.posters().save("swim", PlacedPoster(pool)))

        val saved = phone.savedPoster()!!
        assertArrayEquals(pool.file, saved.image.toBytes())
        assertEquals("#1E3FAE" to false, saved.background to saved.corners)
        assertEquals(true, phone.savedEvent()?.hasPoster)
    }

    @Test
    fun movingAPosterKeepsItsPicture() = runForReal {
        firebase.given("events/swim", swim)
        val phone = firebase.phoneOf("olga")
        phone.posters().save("swim", PlacedPoster(sunset))

        assertEquals(Saving.Done, phone.posters().place("swim", PosterPlacement(zoom = 2f, x = 1f, y = -4f), corners = true))

        val saved = phone.savedPoster()!!
        assertEquals(PosterPlacement(2f, 1f, -4f), PosterPlacement(saved.zoom, saved.x, saved.y))
        assertEquals("#E8502A" to true, saved.background to saved.corners)
        assertArrayEquals(sunset.file, saved.image.toBytes())
    }

    @Test
    fun aPosterThatWasTakenDownCannotBeMoved() = runForReal {
        firebase.given("events/swim", swim)
        val answer = firebase.phoneOf("olga").posters().place("swim", PosterPlacement(), corners = false)
        assertEquals(Saving.Failed(Saving.Reason.EventChanged), answer)
    }

    @Test
    fun removingAPosterTakesItOffTheEventToo() = runForReal {
        firebase.given("events/swim", swim)
        val phone = firebase.phoneOf("olga")
        phone.posters().save("swim", PlacedPoster(sunset))

        assertEquals(Saving.Done, phone.posters().remove("swim"))

        assertNull(phone.savedPoster())
        assertEquals(false, phone.savedEvent()?.hasPoster)
        assertEquals(Saving.Done, phone.posters().remove("swim"))
    }

    @Test
    fun onlyOrganizersCanAddMoveOrRemoveOne() = runForReal {
        firebase.given("events/swim", swim.copy(organizerIds = listOf("olga", "omar")))
        val refused = Saving.Failed(Saving.Reason.SomethingElse)
        val ana = firebase.phoneOf("ana")
        assertEquals(refused, ana.posters().save("swim", PlacedPoster(sunset)))

        val omar = firebase.phoneOf("omar")
        assertEquals(Saving.Done, omar.posters().save("swim", PlacedPoster(sunset)))
        assertEquals(refused, ana.posters().place("swim", PosterPlacement(zoom = 3f), corners = true))
        assertEquals(refused, ana.posters().remove("swim"))
        assertEquals(1f, omar.savedPoster()?.zoom)
        assertEquals(true, omar.savedEvent()?.hasPoster)
    }

    @Test
    fun aRemovedEventGetsNoPoster() = runForReal {
        firebase.given("events/swim", swim.copy(removed = true))
        val answer = firebase.phoneOf("olga").posters().save("swim", PlacedPoster(sunset))
        assertEquals(Saving.Failed(Saving.Reason.EventChanged), answer)
    }
}
