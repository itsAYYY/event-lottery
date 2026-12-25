package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CommentRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val swim = swimDraft.toEvent("olga", "Olga")

    @Before
    fun anEventToTalkAbout() {
        firebase.given("events/swim", swim)
        firebase.given("users/olga", olga)
        firebase.given("users/ana", ana)
    }

    private fun PretendFirebase.Phone.comments() = CommentRepository(database, account)

    private suspend fun PretendFirebase.Phone.commentsOnSwim(): List<Comment> =
        comments().commentsOn("swim").filterIsInstance<Live.Here<List<Comment>>>().first().value

    private fun commentFrom(authorId: String, text: String, minutesAgo: Long) = Comment(
        authorId = authorId,
        authorName = authorId,
        text = text,
        createdAt = Timestamp(now - Duration.ofMinutes(minutesAgo)),
    )

    @Test
    fun commentsAreListedNewestFirst() = runForReal {
        firebase.given("events/swim/comments/one", commentFrom("ana", "Is parking free?", minutesAgo = 20))
        firebase.given("events/swim/comments/two", commentFrom("ben", "Yes, behind the pool.", minutesAgo = 10))

        val texts = firebase.phoneOf("ana").commentsOnSwim().map { it.text }

        assertEquals(listOf("Yes, behind the pool.", "Is parking free?"), texts)
    }

    @Test
    fun anEventWithoutCommentsHasAnEmptyList() = runForReal {
        assertEquals(emptyList<Comment>(), firebase.phoneOf("ana").commentsOnSwim())
    }

    @Test
    fun aNewCommentShowsUpByItself() = runForReal {
        val lists = firebase.phoneOf("ana").comments().commentsOn("swim").filterIsInstance<Live.Here<List<Comment>>>()

        val first = lists
            // Someone else comments while the list is open.
            .onEach { firebase.given("events/swim/comments/one", commentFrom("ben", "See you there!", minutesAgo = 0)) }
            .first { it.value.isNotEmpty() }

        assertEquals(listOf("See you there!"), first.value.map { it.text })
    }

    @Test
    fun commentsOnAPrivateEventStayPrivate() = runForReal {
        firebase.given("events/swim", swim.copy(inviteOnly = true))
        val answer = firebase.phoneOf("ana").comments().commentsOn("swim").first { it != Live.Loading }
        assertEquals(Live.Failed(Problem.NotAllowed), answer)
    }

    @Test
    fun aPostedCommentShowsWhoWroteIt() = runForReal {
        val phone = firebase.phoneOf("ana")

        assertEquals(Saving.Done, phone.comments().post("swim", "one", " Is parking free? "))

        val posted = phone.commentsOnSwim().single()
        assertNotNull(posted.createdAt)
        assertEquals(Comment("one", "ana", "Ana", "Is parking free?", createdAt = posted.createdAt), posted)
    }

    @Test
    fun postingAgainAfterALostAnswerPostsOnce() = runForReal {
        val phone = firebase.phoneOf("ana")
        phone.comments().post("swim", "one", "Is parking free?")

        assertEquals(Saving.Done, phone.comments().post("swim", "one", "Is parking free?"))

        assertEquals(1, phone.commentsOnSwim().size)
    }

    @Test
    fun theLongestCommentIsAccepted() = runForReal {
        val saving = firebase.phoneOf("ana").comments().post("swim", "one", "é".repeat(COMMENT_LENGTH))
        assertEquals(Saving.Done, saving)
    }

    @Test
    fun commentingNeedsAProfile() = runForReal {
        val saving = firebase.phoneOf("ben").comments().post("swim", "one", "Hello")
        assertEquals(Saving.Failed(Saving.Reason.NoProfile), saving)
    }

    @Test
    fun onlyAnOrganizersCommentIsMarkedAsOne() = runForReal {
        val olgasPhone = firebase.phoneOf("olga")

        assertEquals(Saving.Done, olgasPhone.comments().post("swim", "one", "Parking is free."))
        firebase.phoneOf("ana").comments().post("swim", "two", "Thanks!")

        val marks = olgasPhone.commentsOnSwim().associate { it.authorName to it.byOrganizer }
        assertEquals(mapOf("Olga" to true, "Ana" to false), marks)
    }

    @Test
    fun coOrganizersCountAsOrganizers() = runForReal {
        firebase.given("events/swim", swim.copy(organizerIds = listOf("olga", "ana")))
        val phone = firebase.phoneOf("ana")

        assertEquals(Saving.Done, phone.comments().post("swim", "one", "See you there!"))

        assertTrue(phone.commentsOnSwim().single().byOrganizer)
    }

    @Test
    fun aRemovedEventTakesNoMoreComments() = runForReal {
        firebase.given("events/swim", swim.copy(removed = true))
        val saving = firebase.phoneOf("olga").comments().post("swim", "one", "Hello")
        assertEquals(Saving.Failed(Saving.Reason.EventChanged), saving)
    }

    @Test
    fun organizersCanDeleteAnyCommentOnTheirEvent() = runForReal {
        firebase.given("events/swim/comments/one", commentFrom("ana", "Buy my shoes", minutesAgo = 5))
        val phone = firebase.phoneOf("olga")

        assertEquals(Saving.Done, phone.comments().delete("swim", "one"))

        assertEquals(emptyList<Comment>(), phone.commentsOnSwim())
    }

    @Test
    fun peopleCanDeleteTheirOwnComment() = runForReal {
        firebase.given("events/swim/comments/one", commentFrom("ana", "Never mind", minutesAgo = 5))
        assertEquals(Saving.Done, firebase.phoneOf("ana").comments().delete("swim", "one"))
    }

    @Test
    fun nobodyElseCanDeleteAComment() = runForReal {
        firebase.given("events/swim/comments/one", commentFrom("ana", "Is parking free?", minutesAgo = 5))
        val phone = firebase.phoneOf("ben")

        assertEquals(Saving.Failed(Saving.Reason.SomethingElse), phone.comments().delete("swim", "one"))

        assertEquals(1, phone.commentsOnSwim().size)
    }
}
