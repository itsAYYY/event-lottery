package io.github.itsayyy.eventlottery.organizing

import androidx.lifecycle.SavedStateHandle
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WithoutConnectionTest {
    @get:Rule
    val phone = OfflinePhone()

    private val noConnection = Saving.Failed(Saving.Reason.NoConnection)

    @Test
    fun creatingAnEventSaysThereIsNoConnection() = runForReal {
        assertEquals(noConnection, EventRepository(phone.database, phone.account).create("swim", swimDraft))
    }

    @Test
    fun deletingACommentSaysThereIsNoConnection() = runForReal {
        assertEquals(noConnection, CommentRepository(phone.database, phone.account).delete("swim", "one"))
    }

    @Test
    fun aCommentThatCouldNotBeDeletedComesBack() = runForReal {
        val model = CommentsViewModel("swim", flowOf(Live.Loading), phone.account.userId, CommentRepository(phone.database, phone.account), SavedStateHandle())
        val parking = Comment(id = "one", authorId = "ana", authorName = "Ana", text = "Is parking free?")
        model.delete(parking)
        model.deleteForEveryone()
        val doing = model.state.map { it.doing }.first { it.note != null }
        assertEquals(CommentNote(R.string.comment_delete_offline, parking), doing.note)
        assertEquals(emptySet<String>(), doing.deleted)
    }

    @Test
    fun savingMovingOrRemovingAPosterSaysThereIsNoConnection() = runForReal {
        val poster = PlacedPoster(PosterPicture(byteArrayOf(1), "#FFFFFF"))
        val posters = PosterRepository(phone.database)
        assertEquals(noConnection, posters.save("swim", poster))
        assertEquals(noConnection, posters.place("swim", PosterPlacement(), corners = true))
        assertEquals(noConnection, posters.remove("swim"))
    }

    @Test
    fun aPrivateEventsCodeSaysThereIsNoConnection() = runForReal {
        val codes = InviteCodeRepository(phone.database, phone.account)
        val shown = codes.codesFor("swim").first { it != ShownCode.Making }
        assertEquals(ShownCode.Missing(Saving.Reason.NoConnection), shown)
        assertEquals(InviteScan.NoConnection, codes.scan(ScannedInvite("swim", "Qw3rTyUiOpAsDfGhJkL9")))
    }

    @Test
    fun commentsThatWereNeverLoadedAreNotShownAsNone() = runForReal {
        val answer = CommentRepository(phone.database, phone.account).commentsOn("swim").first { it != Live.Loading }
        assertEquals(Live.Failed(Problem.NoConnection), answer)
    }
}
