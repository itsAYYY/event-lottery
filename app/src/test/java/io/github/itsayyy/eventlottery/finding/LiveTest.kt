package io.github.itsayyy.eventlottery.finding

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LiveTest {
    private val fromPhone = Answer("saved", isEmpty = false, isFromServer = false)
    private val fromServer = Answer("new", isEmpty = false, isFromServer = true)
    private val nothingOnPhone = Answer("nothing", isEmpty = true, isFromServer = false)
    private val nothingOnServer = Answer("nothing", isEmpty = true, isFromServer = true)

    @Test
    fun whatThePhoneSavedShowsUntilTheServerAnswers() = runTest {
        val seen = flow {
            emit(fromPhone)
            delay(PATIENCE / 2)
            emit(fromServer)
        }.asLive().toList()
        assertEquals(listOf(Live.Loading, Live.Here("saved"), Live.Here("new")), seen)
    }

    @Test
    fun aQuietServerMeansTheSavedCopyIsOld() = runTest {
        val seen = flowOf(fromPhone).asLive().toList()
        assertEquals(listOf(Live.Loading, Live.Here("saved"), Live.Here("saved", isOld = true)), seen)
    }

    @Test
    fun nothingOnThePhoneAndAQuietServerMeansNoConnection() = runTest {
        val seen = flowOf(nothingOnPhone).asLive().toList()
        assertEquals(listOf(Live.Loading, Live.Failed(Problem.NoConnection)), seen)
    }

    @Test
    fun nothingOnTheServerIsAnAnswer() = runTest {
        val seen = flowOf(nothingOnServer).asLive().toList()
        assertEquals(listOf(Live.Loading, Live.Here("nothing")), seen)
    }

    @Test
    fun theSavedCopyIsReplacedOnceTheConnectionIsBack() = runTest {
        val seen = flow {
            emit(fromPhone)
            delay(PATIENCE * 2)
            emit(fromServer)
        }.asLive().toList()
        assertEquals(Live.Here("new"), seen.last())
    }

    @Test
    fun failuresAreToldApart() {
        assertEquals(Problem.NotAllowed, FirebaseFirestoreException("Pretend", Code.PERMISSION_DENIED).problem)
        assertEquals(Problem.NoConnection, FirebaseFirestoreException("Pretend", Code.UNAVAILABLE).problem)
        assertEquals(Problem.SomethingElse, FirebaseFirestoreException("Pretend", Code.INTERNAL).problem)
    }

    @Test
    fun aFailureFromTheDatabaseIsShown() = runTest {
        val seen = flow<Answer<String>> { throw FirebaseFirestoreException("Pretend", Code.PERMISSION_DENIED) }.asLive().toList()
        assertEquals(listOf(Live.Loading, Live.Failed(Problem.NotAllowed)), seen)
    }

    @Test
    fun aRefusalWrappedInACancellationIsShownToo() = runTest {
        val refusal = FirebaseFirestoreException("Pretend", Code.PERMISSION_DENIED)
        val seen = callbackFlow<Answer<String>> { cancel("Pretend", refusal); awaitClose() }.asLive().toList()
        assertEquals(listOf(Live.Loading, Live.Failed(Problem.NotAllowed)), seen)
    }

    @Test
    fun loadingAgainIsOnlyShownWhenThereWasNothing() = runTest {
        val here = Live.Here("swim")
        val failed = Live.Failed(Problem.SomethingElse)
        val seen = flowOf(Live.Loading, failed, Live.Loading, here, Live.Loading, here, failed, Live.Loading).withoutLoadingAgain().toList()
        assertEquals(listOf(Live.Loading, failed, Live.Loading, here, here, failed, Live.Loading), seen)
    }

    @Test
    fun whatWasThereIsStillKnownWhenAScreenComesBack() = runTest {
        val events = flowOf(Live.Loading, Live.Here("swim")).withoutLoadingAgain()
        events.toList()
        assertEquals(listOf(Live.Here("swim")), events.toList())
    }

    @Test
    fun aMistakeInTheAppIsNotHidden() {
        assertThrows(IllegalStateException::class.java) {
            runTest { flow<Answer<String>> { error("A bug") }.asLive().toList() }
        }
    }
}
