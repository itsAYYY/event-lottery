package io.github.itsayyy.eventlottery.organizing

import io.github.itsayyy.eventlottery.data.Profile
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Whole minutes, because that's what people pick. */
val now: Instant = Instant.now().truncatedTo(ChronoUnit.MINUTES)

/** A draft with everything filled in, ready to be saved. */
val swimDraft = EventDraft(
    name = "Learn to swim",
    description = "Bring a towel.",
    place = "Rec centre",
    startsAt = now + Duration.ofDays(10),
    registrationOpensAt = now - Duration.ofDays(1),
    registrationClosesAt = now + Duration.ofDays(5),
    spots = 20,
)

val olga = Profile("Olga", "olga@example.com")
val ana = Profile("Ana", "ana@example.com")
