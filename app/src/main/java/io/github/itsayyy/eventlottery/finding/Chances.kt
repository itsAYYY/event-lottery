package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.isOver
import java.time.Instant
import kotlin.math.roundToInt

/** Roughly how many people out of how many would get a spot, like 4 in 10. It's rounded, and never a promise. */
data class Chances(val picked: Int, val outOf: Int) {
    val isEveryone: Boolean get() = picked == outOf
}

/** If the names were drawn right now. Null when nobody is waiting, or when this event's draw is behind us. */
fun Event.chances(now: Instant): Chances? {
    if (waitingCount == 0 || drawnAt != null || removed || isOver(now)) return null
    if (waitingCount <= spots) return Chances(1, 1)
    val share = spots.toFloat() / waitingCount
    // Never 10 in 10, because somebody would be left out.
    if (share >= 0.1f) return Chances((share * 10).roundToInt().coerceAtMost(9), 10)
    val outOf = (1 / share).roundToInt()
    return Chances(1, if (outOf < 20) outOf else (outOf / 10f).roundToInt() * 10)
}
