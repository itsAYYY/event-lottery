package io.github.itsayyy.eventlottery.organizing

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CommentsPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val swim = swimDraft.toEvent("olga", "Olga").copy(id = "swim")
    private val question = Comment("one", "ana", "Ana", "Is parking free?", createdAt = Timestamp(now))
    private val answer = Comment("two", "olga", "Olga", "Yes, behind the pool.", byOrganizer = true, createdAt = Timestamp(now))
    private val happened = mutableListOf<String>()
    private val taps = CommentsTaps(
        onBack = { happened += "back" },
        onType = { happened += "typed $it" },
        onPost = { happened += "post" },
        onDelete = { happened += "delete ${it.id}" },
        onUndoDelete = { happened += "undo" },
        onTryAgain = { happened += "again" },
    )

    private fun show(
        me: String,
        comments: Live<List<Comment>> = Live.Here(listOf(answer, question)),
        typed: String = "",
        doing: CommentsDoing = CommentsDoing(),
        event: Event = swim,
    ) = compose.setContent { EventLotteryTheme { CommentsPage(CommentsState(event, me, comments, doing), typed, now, taps) } }

    @Test
    fun peopleCanOnlyDeleteTheirOwn() {
        show(me = "ana")
        compose.onNodeWithText("You").assertExists()
        compose.onNodeWithContentDescription("Delete Olga's comment").assertDoesNotExist()
        compose.onNodeWithContentDescription("Delete your comment").performScrollTo().performClick()
        assertEquals(listOf("delete one"), happened)
    }

    @Test
    fun organizersCanDeleteEveryComment() {
        show(me = "olga")
        compose.onNodeWithContentDescription("Delete your comment").assertExists()
        compose.onNodeWithContentDescription("Delete Ana's comment").assertExists()
    }

    @Test
    fun onlyOrganizersHaveTheTag() {
        show(me = "ben")
        compose.onAllNodesWithText("Organizer", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun theCountOnlyShowsNearTheEnd() {
        show(me = "ana", typed = "a".repeat(399))
        compose.onNodeWithText("letters", substring = true).assertDoesNotExist()
    }

    @Test
    fun theCountSaysHowMuchRoomIsLeft() {
        show(me = "ana", typed = "a".repeat(400))
        compose.onNodeWithText("400 of 500 letters").assertExists()
    }

    @Test
    fun oneLetterTooManySaysSo() {
        show(me = "ana", typed = "a".repeat(501))
        compose.onNodeWithText("1 letter too many").assertExists()
    }

    @Test
    fun postingNothingShowsWhereToStart() {
        show(me = "ana", typed = "  ")
        compose.onNodeWithText("Post").performClick()
        compose.onNodeWithContentDescription("Ask or say something").assertIsFocused()
        assertEquals(emptyList<String>(), happened)
    }

    @Test
    fun aCommentCanOnlyBePostedOnceAtATime() {
        show(me = "ana", typed = "Hello", doing = CommentsDoing(isPosting = true))
        compose.onNodeWithText("Posting…").assertIsNotEnabled()
    }

    @Test
    fun deletingCanBeUndone() {
        show(me = "ana", doing = CommentsDoing(note = CommentNote(R.string.comment_deleted, canUndo = true)))
        compose.onNodeWithText("Undo").performClick()
        assertEquals(listOf("undo"), happened)
    }

    @Test
    fun nobodyCanWriteOnARemovedEvent() {
        show(me = "ana", event = swim.copy(removed = true))
        compose.onNodeWithText("Is parking free?").assertExists()
        compose.onNodeWithText("Post").assertDoesNotExist()
    }

    @Test
    fun aListThatWillNotLoadCanBeTriedAgain() {
        show(me = "ana", comments = Live.Failed(Problem.SomethingElse))
        compose.onNodeWithText("Try again").performScrollTo().performClick()
        assertEquals(listOf("again"), happened)
    }
}
