package io.github.itsayyy.eventlottery.finding

import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * The time now, and again at the start of every minute. Organizers pick their dates in whole minutes, so
 * a screen that follows this opens and closes joining exactly on time.
 */
fun Clock.minutes(): Flow<Instant> = flow {
    while (true) {
        val now = instant()
        emit(now)
        delay(MINUTE - now.toEpochMilli() % MINUTE)
    }
}

private const val MINUTE = 60_000L
