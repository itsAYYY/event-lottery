package io.github.itsayyy.eventlottery.organizing

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull

/** The QR code an organizer has on their screen. A public event's always works, so the others are for private ones. */
sealed interface ShownCode {
    data object Making : ShownCode

    /** [link] is what the QR code says. */
    data class Works(val link: String) : ShownCode

    /** There's no code to show right now. A new one is tried every few seconds. */
    data class Missing(val why: Saving.Reason) : ShownCode
}

/**
 * Codes from [make], each one replaced just before it runs out, so nobody ever scans a dead one off the screen.
 *
 * The server only starts counting after the phone asks for a code. Counting from the moment of asking is
 * therefore always on the safe side, and it doesn't matter what time the phone thinks it is.
 */
internal fun freshCodes(time: TimeSource = TimeSource.Monotonic, make: suspend () -> ShownCode): Flow<ShownCode> = flow {
    emit(ShownCode.Making)
    while (true) {
        val asked = time.markNow()
        val code = withTimeoutOrNull(HEAD_START) { make() } ?: ShownCode.Missing(Saving.Reason.NoConnection)
        emit(code)
        delay(if (code is ShownCode.Works) CODE_LASTS - HEAD_START - asked.elapsedNow() else TRY_AGAIN)
    }
}

/** The rules say the same. */
internal val CODE_LASTS = 10.minutes

/** How long before the end the next code is made. If that fails, there's no code instead of a dead one. */
internal val HEAD_START = 15.seconds
internal val TRY_AGAIN = 5.seconds
