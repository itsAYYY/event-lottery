package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.data.Event
import java.time.Instant

/** An event that already exists, ready to be changed by its organizer. */
fun Event.toDraft() = EventDraft(
    name = name,
    description = description,
    place = place,
    startsAt = startsAt.toInstant(),
    endsAt = endsAt?.toInstant(),
    repeatsWeekly = repeatsWeekly,
    priceCents = priceCents,
    inviteOnly = inviteOnly,
    verifiedOnly = verifiedOnly,
    registrationOpensAt = registrationOpensAt.toInstant(),
    registrationClosesAt = registrationClosesAt.toInstant(),
    spots = spots,
    waitingListLimit = waitingListLimit,
    needsLocation = needsLocation,
    answerDays = answerDays,
)

/** Like [problems], but for changing [event], which people may have joined or been picked for by now. */
fun EventDraft.problemsChanging(event: Event, now: Instant): Set<DraftProblem> = buildSet {
    addAll(problems(now))
    // A day that's over is only a problem for someone who's choosing a new one.
    if (startsAt == event.startsAt.toInstant()) remove(DraftProblem.StartsInThePast)
    if (registrationClosesAt == event.registrationClosesAt.toInstant()) remove(DraftProblem.RegistrationAlreadyOver)
    if (spots != null && spots < event.takenSpots) add(DraftProblem.SpotsAlreadyTaken)
    if (event.drawnAt != null && answerDays != event.answerDays) add(DraftProblem.AnswerDaysAlreadyPromised)
}

/**
 * The fields to save when an organizer turned [before] into [after].
 *
 * Only what they changed, because someone else can be organizing the same event right now. Saving the
 * whole form would undo the other person's changes.
 */
internal fun changedFields(before: EventDraft, after: EventDraft): Map<String, Any?> {
    val old = before.fields()
    return after.fields().filter { (name, value) -> old[name] != value }
}

private fun EventDraft.fields(): Map<String, Any?> = mapOf(
    Event::name.name to name.trim(),
    Event::description.name to description.trim(),
    Event::place.name to place.trim(),
    Event::startsAt.name to startsAt?.let(::Timestamp),
    Event::endsAt.name to endsAt?.let(::Timestamp),
    Event::repeatsWeekly.name to repeatsWeekly,
    Event::priceCents.name to priceCents,
    Event::inviteOnly.name to inviteOnly,
    Event::verifiedOnly.name to verifiedOnly,
    Event::registrationOpensAt.name to registrationOpensAt?.let(::Timestamp),
    Event::registrationClosesAt.name to registrationClosesAt?.let(::Timestamp),
    Event::spots.name to spots,
    Event::waitingListLimit.name to waitingListLimit,
    Event::needsLocation.name to needsLocation,
    Event::answerDays.name to answerDays,
)
