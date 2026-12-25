package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.PretendSignIn
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** A phone that can't reach Firebase. Nothing ever answers on port 1. */
@RunWith(RobolectricTestRunner::class)
class WithoutConnectionTest {
    private val app = FirebaseApp.initializeApp(
        RuntimeEnvironment.getApplication(),
        FirebaseOptions.Builder().setProjectId("demo-offline").setApplicationId("1:1:android:1").setApiKey("demo").build(),
        "offline",
    )
    private val database = Database(FirebaseFirestore.getInstance(app).apply { useEmulator("127.0.0.1", 1) })
    private val account = PhoneAccount(PretendSignIn(savedUserId = "olga"), CoroutineScope(Dispatchers.Default))
    private val noConnection = Saving.Failed(Saving.Reason.NoConnection)

    @After
    fun forgetThisPhone() = app.delete()

    @Test
    fun creatingAnEventSaysThereIsNoConnection() = runForReal {
        assertEquals(noConnection, EventRepository(database, account).create("swim", swimDraft))
    }

    @Test
    fun deletingACommentSaysThereIsNoConnection() = runForReal {
        assertEquals(noConnection, CommentRepository(database, account).delete("swim", "one"))
    }

    @Test
    fun commentsThatWereNeverLoadedAreNotShownAsNone() = runForReal {
        val answer = CommentRepository(database, account).commentsOn("swim").first { it != Live.Loading }
        assertEquals(Live.Failed(Problem.NoConnection), answer)
    }
}
