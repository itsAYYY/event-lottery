package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatabaseTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val ana = Profile("Ana", "ana@example.com", createdAt = Timestamp(1_800_000_000, 0))

    @Test
    fun peopleCanReadTheirOwnProfile() = runForReal {
        firebase.given("users/ana", ana)
        val phone = firebase.phoneOf("ana")
        assertEquals(ana, phone.database.users.document("ana").get().await().toObject<Profile>())
    }

    @Test
    fun theRulesHideItFromEveryoneElse() = runForReal {
        firebase.given("users/ana", ana)
        val phone = firebase.phoneOf("ben")
        val refusal = runCatching { phone.database.users.document("ana").get().await() }.exceptionOrNull()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, (refusal as FirebaseFirestoreException).code)
    }

    @Test
    fun anEventPutInPlaceWithoutATimeGetsOne() = runForReal {
        firebase.given("events/swim", Event(name = "Learn to swim"))
        val saved = firebase.phoneOf("ana").database.events.document("swim").get().await().toObject<Event>()
        assertNotNull(saved!!.createdAt)
    }
}
