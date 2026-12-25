package io.github.itsayyy.eventlottery.draw

import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.PretendSignIn
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
    private val account = PhoneAccount(PretendSignIn(savedUserId = "ana"), CoroutineScope(Dispatchers.Default))

    @After
    fun forgetThisPhone() = app.delete()

    @Test
    fun drawingSaysThereIsNoConnection() = runForReal {
        assertEquals(DrawOutcome.Failed(Problem.NoConnection), DrawRepository(database).drawNames("swim"))
    }

    @Test
    fun acceptingSaysThereIsNoConnection() = runForReal {
        assertEquals(AnswerResult.NoConnection, AnswerRepository(database, account).accept("swim"))
    }

    @Test
    fun cancellingSomeoneSaysThereIsNoConnection() = runForReal {
        assertEquals(CancelResult.Failed(Problem.NoConnection), PeopleRepository(database).cancel("swim", "ben"))
    }
}
