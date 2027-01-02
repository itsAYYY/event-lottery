package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.data.Event
import java.time.Duration
import java.time.Instant

/**
 * From when on people hear that the time to accept a spot is running out: a day before it does. When they only had one
 * day, that would be right after the draw, so then it's 6 hours. Organizers hear at the same time who hasn't answered.
 */
internal fun Event.hurriesFrom(deadline: Instant): Instant = deadline - Duration.ofHours(if (answerDays > 1) 24 else 6)

internal fun Event.isHurrying(deadline: Instant, now: Instant): Boolean = now >= hurriesFrom(deadline) && now < deadline
