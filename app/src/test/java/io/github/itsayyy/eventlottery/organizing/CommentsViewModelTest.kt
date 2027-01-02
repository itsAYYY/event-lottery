package io.github.itsayyy.eventlottery.organizing

import androidx.lifecycle.SavedStateHandle
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Source
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.EventRepository as FindingEvents
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CommentsViewModelTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val swim = swimDraft.toEvent("olga", "Olga")

    @Before
    fun anEventWithTwoComments() {
        firebase.given("events/swim", swim)
        firebase.given("users/olga", olga)
        firebase.given("users/ana", ana)
        firebase.given("events/swim/comments/parking", comment("ana", "Is parking free?", minutesAgo = 20))
        firebase.given("events/swim/comments/yes", comment("olga", "Yes, behind the pool.", minutesAgo = 10))
    }

    private fun comment(authorId: String, text: String, minutesAgo: Long) = Comment(
        authorId = authorId,
        authorName = authorId,
        text = text,
        createdAt = Timestamp(now - Duration.ofMinutes(minutesAgo)),
    )

    private fun PretendFirebase.Phone.model(saved: SavedStateHandle = SavedStateHandle()) = CommentsViewModel(
        eventId = "swim",
        event = FindingEvents(database).event("swim"),
        me = account.userId,
        comments = CommentRepository(database, account),
        saved = saved,
    )

    private suspend fun CommentsViewModel.until(check: (CommentsState) -> Boolean) = state.first(check)

    private suspend fun CommentsViewModel.untilListed(vararg ids: String) = until { it.event != null && it.ids == ids.toList() }

    private val CommentsState.ids get() = (comments as? Live.Here)?.value?.map { it.id }

    private fun CommentsState.called(id: String) = (comments as Live.Here).value.single { it.id == id }

    /** What everyone else sees. */
    private suspend fun PretendFirebase.Phone.savedIds() =
        database.comments("swim").get(Source.SERVER).await().documents.map { it.id }.toSet()

    @Test
    fun postingClearsTheBoxAndShowsTheComment() = runForReal {
        val model = firebase.phoneOf("ana").model()
        model.untilListed("yes", "parking")
        model.type("Thanks!")
        model.post()

        val shown = model.until { (it.comments as? Live.Here)?.value?.size == 3 }

        assertEquals("Thanks!", (shown.comments as Live.Here).value.first().text)
        assertEquals("", model.typed.first { it.isEmpty() })
    }

    @Test
    fun withoutANameTheyAreAskedForOneAndKeepWhatTheyTyped() = runForReal {
        val phone = firebase.phoneOf("ben")
        val model = phone.model()
        model.untilListed("yes", "parking")
        model.type("Hi everyone")
        model.post()

        model.until { it.doing.question == CommentQuestion.AddName }

        assertEquals("Hi everyone", model.typed.value)
        assertEquals(setOf("yes", "parking"), phone.savedIds())
    }

    @Test
    fun afterAddingANameTheSameCommentCanBePosted() = runForReal {
        val model = firebase.phoneOf("ben").model()
        model.untilListed("yes", "parking")
        model.type("Hi everyone")
        model.post()
        model.until { it.doing.question == CommentQuestion.AddName }
        model.closeQuestion()

        firebase.given("users/ben", Profile("Ben", "ben@example.com"))
        model.post()

        val shown = model.until { (it.comments as? Live.Here)?.value?.size == 3 }
        assertEquals("Ben", (shown.comments as Live.Here).value.first().authorName)
    }

    @Test
    fun whatWasTypedSurvivesThePhoneClosingTheApp() = runForReal {
        val saved = SavedStateHandle()
        val phone = firebase.phoneOf("ana")
        phone.model(saved).type("Is there a")
        assertEquals("Is there a", phone.model(saved).typed.value)
    }

    @Test
    fun aRemovedEventSaysWhyNothingIsPosted() = runForReal {
        val model = firebase.phoneOf("olga").model()
        model.untilListed("yes", "parking")
        firebase.given("events/swim", swim.copy(removed = true))
        model.type("Anyone there?")
        model.post()

        assertEquals(Saving.Reason.EventChanged, model.until { it.doing.whyNotPosted != null }.doing.whyNotPosted)
        assertEquals("Anyone there?", model.typed.value)
    }

    @Test
    fun someoneWhoNeverJoinedCannotSeeCommentsOnARemovedEvent() = runForReal {
        firebase.given("events/swim", swim.copy(removed = true))
        val model = firebase.phoneOf("ana").model()
        assertEquals(Live.Failed(Problem.NotAllowed), model.until { it.comments != Live.Loading }.comments)
    }

    @Test
    fun aDeletedCommentIsStillSavedWhileItCanComeBack() = runForReal {
        val phone = firebase.phoneOf("ana")
        val model = phone.model()
        model.delete(model.untilListed("yes", "parking").called("parking"))

        assertTrue(model.untilListed("yes").doing.note!!.canUndo)
        assertEquals(setOf("yes", "parking"), phone.savedIds())

        model.undoDelete()

        model.untilListed("yes", "parking")
        model.noteIsGone()
        delay(500)
        assertEquals(setOf("yes", "parking"), phone.savedIds())
    }

    @Test
    fun onceTheMessageIsGoneTheCommentIsToo() = runForReal {
        val phone = firebase.phoneOf("ana")
        val model = phone.model()
        model.delete(model.untilListed("yes", "parking").called("parking"))
        model.untilListed("yes")
        model.noteIsGone()
        phone.untilSaved("yes")
        assertNull(model.until { it.doing.note == null }.doing.note)
    }

    @Test
    fun deletingASecondOneFinishesTheFirst() = runForReal {
        firebase.given("events/swim/comments/thanks", comment("ana", "Thanks!", minutesAgo = 5))
        val phone = firebase.phoneOf("ana")
        val model = phone.model()
        val all = model.untilListed("thanks", "yes", "parking")
        model.delete(all.called("parking"))
        model.delete(all.called("thanks"))
        phone.untilSaved("yes", "thanks")

        model.undoDelete()

        model.untilListed("thanks", "yes")
    }

    @Test
    fun organizersAreAskedBeforeDeletingSomeoneElses() = runForReal {
        val phone = firebase.phoneOf("olga")
        val model = phone.model()
        val parking = model.untilListed("yes", "parking").called("parking")
        model.delete(parking)
        assertEquals(CommentQuestion.Delete(parking), model.until { it.doing.question != null }.doing.question)
        assertEquals(setOf("yes", "parking"), phone.savedIds())

        model.deleteForEveryone()

        val note = model.until { it.doing.note != null }.doing.note!!
        assertFalse(note.canUndo)
        assertEquals(setOf("yes"), phone.savedIds())
    }

    /** Waits until exactly these are saved. */
    private suspend fun PretendFirebase.Phone.untilSaved(vararg ids: String) {
        withTimeout(10.seconds) { while (savedIds() != ids.toSet()) delay(50) }
    }
}
