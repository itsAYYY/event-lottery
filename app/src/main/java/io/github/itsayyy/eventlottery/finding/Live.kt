package io.github.itsayyy.eventlottery.finding

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.snapshots
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest

/** Something from the database that a screen keeps watching. It changes by itself when the database does. */
sealed interface Live<out T> {
    data object Loading : Live<Nothing>

    /** [isOld] means there's no connection, and this is what the phone saved earlier. */
    data class Here<T>(val value: T, val isOld: Boolean = false) : Live<T>

    data class Failed(val why: Problem) : Live<Nothing>
}

enum class Problem {
    /** Nothing was saved on the phone either. */
    NoConnection,

    /** The database rules said no, like for a private event someone wasn't invited to. */
    NotAllowed,
    SomethingElse,
}

fun <T, R> Live<T>.map(change: (T) -> R): Live<R> = when (this) {
    is Live.Here -> Live.Here(change(value), isOld)
    is Live.Failed -> this
    Live.Loading -> Live.Loading
}

fun <T> Query.live(read: (QuerySnapshot) -> T): Flow<Live<T>> =
    snapshots(MetadataChanges.INCLUDE)
        .map { Answer(read(it), isEmpty = it.isEmpty, isFromServer = !it.metadata.isFromCache) }
        .asLive()

fun <T> DocumentReference.live(read: (DocumentSnapshot) -> T): Flow<Live<T>> =
    snapshots(MetadataChanges.INCLUDE)
        .map { Answer(read(it), isEmpty = !it.exists(), isFromServer = !it.metadata.isFromCache) }
        .asLive()

/** One answer from Firestore, which first looks on the phone and then asks the server. */
internal data class Answer<T>(val value: T, val isEmpty: Boolean, val isFromServer: Boolean)

/**
 * Firestore gives what's saved on the phone right away, even with a good connection. So that alone doesn't
 * mean the phone is offline. Only when the server stays quiet for [PATIENCE] do we say so.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> Flow<Answer<T>>.asLive(): Flow<Live<T>> = transformLatest<_, Live<T>> { answer ->
    // "Nothing saved on the phone" isn't the same as "nothing exists".
    val isUseful = answer.isFromServer || !answer.isEmpty
    if (isUseful) emit(Live.Here(answer.value))
    if (!answer.isFromServer) {
        delay(PATIENCE)
        emit(if (isUseful) Live.Here(answer.value, isOld = true) else Live.Failed(Problem.NoConnection))
    }
}.onStart {
    emit(Live.Loading)
}.catch { failure ->
    // When the database refuses, `snapshots` says it was cancelled and puts the real reason somewhere inside.
    val reason = generateSequence(failure) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    emit(Live.Failed((reason ?: throw failure).problem))
}

internal val FirebaseFirestoreException.problem: Problem
    get() = when (code) {
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
        -> Problem.NoConnection
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> Problem.NotAllowed
        else -> Problem.SomethingElse
    }

internal val PATIENCE = 2.seconds
