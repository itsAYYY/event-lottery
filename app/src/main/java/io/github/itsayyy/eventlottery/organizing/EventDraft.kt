package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.data.Event
import java.time.Instant

/** An event as the organizer has filled it in so far. Null means they haven't chosen yet. */
data class EventDraft(
    val name: String = "",
    val description: String = "",
    val place: String = "",
    val startsAt: Instant? = null,
    val endsAt: Instant? = null,
    val repeatsWeekly: Boolean = false,
    val priceCents: Int = 0,
    /** A private event isn't listed, and people need an invite to join it. */
    val inviteOnly: Boolean = false,
    /** Whether joining needs a confirmed email or a Google account. */
    val verifiedOnly: Boolean = false,
    val registrationOpensAt: Instant? = null,
    val registrationClosesAt: Instant? = null,
    val spots: Int? = null,
    /** How many people can join. Null for no limit, which is what an event starts with. */
    val waitingListLimit: Int? = null,
    /** Whether people have to share where they are when they join. */
    val needsLocation: Boolean = false,
    val answerDays: Int = 3,
)

/** Something in a draft that has to change before it can be saved. */
enum class DraftProblem {
    NameMissing,
    NameTooLong,
    DescriptionTooLong,
    PlaceMissing,
    PlaceTooLong,
    StartMissing,
    StartsInThePast,
    EndsBeforeItStarts,
    PriceBelowZero,
    RegistrationOpeningMissing,
    RegistrationClosingMissing,
    RegistrationClosesBeforeItOpens,
    RegistrationClosesAfterTheStart,
    RegistrationAlreadyOver,
    SpotsMissing,
    SpotsOutOfRange,

    /** More people already have a spot than there would be. */
    SpotsAlreadyTaken,
    WaitingListLimitBelowOne,

    /** Some spots could never be filled. */
    WaitingListLimitBelowSpots,
    AnswerDaysOutOfRange,

    /** The people who were picked have been told how long they have. */
    AnswerDaysAlreadyPromised,
}

/** What fits on the screens. The database rules allow a little more, and refuse anything beyond that. */
object EventLimits {
    const val NAME_LENGTH = 60
    const val DESCRIPTION_LENGTH = 400
    const val PLACE_LENGTH = 80
    val spots = 1..999
    val answerDays = 1..14
}

/** Everything that's wrong at [now], all at once, so the organizer doesn't have to find out one at a time. */
fun EventDraft.problems(now: Instant): Set<DraftProblem> = buildSet {
    if (name.isBlank()) add(DraftProblem.NameMissing)
    if (name.trim().length > EventLimits.NAME_LENGTH) add(DraftProblem.NameTooLong)
    if (description.trim().length > EventLimits.DESCRIPTION_LENGTH) add(DraftProblem.DescriptionTooLong)
    if (place.isBlank()) add(DraftProblem.PlaceMissing)
    if (place.trim().length > EventLimits.PLACE_LENGTH) add(DraftProblem.PlaceTooLong)
    if (startsAt == null) add(DraftProblem.StartMissing)
    if (startsAt != null && startsAt <= now) add(DraftProblem.StartsInThePast)
    if (startsAt != null && endsAt != null && endsAt <= startsAt) add(DraftProblem.EndsBeforeItStarts)
    if (priceCents < 0) add(DraftProblem.PriceBelowZero)
    if (registrationOpensAt == null) add(DraftProblem.RegistrationOpeningMissing)
    if (registrationClosesAt == null) add(DraftProblem.RegistrationClosingMissing)
    if (registrationClosesAt != null) {
        if (registrationOpensAt != null && registrationClosesAt <= registrationOpensAt) add(DraftProblem.RegistrationClosesBeforeItOpens)
        if (startsAt != null && registrationClosesAt > startsAt) add(DraftProblem.RegistrationClosesAfterTheStart)
        // The rules don't check this one, but nobody could ever join.
        if (registrationClosesAt <= now) add(DraftProblem.RegistrationAlreadyOver)
    }
    if (spots == null) add(DraftProblem.SpotsMissing)
    if (spots != null && spots !in EventLimits.spots) add(DraftProblem.SpotsOutOfRange)
    if (waitingListLimit != null && waitingListLimit < 1) add(DraftProblem.WaitingListLimitBelowOne)
    if (waitingListLimit != null && spots != null && waitingListLimit < spots) add(DraftProblem.WaitingListLimitBelowSpots)
    if (answerDays !in EventLimits.answerDays) add(DraftProblem.AnswerDaysOutOfRange)
}

/** The new event this draft becomes. Only works once [problems] has nothing left. */
fun EventDraft.toEvent(ownerId: String, ownerName: String) = Event(
    name = name.trim(),
    description = description.trim(),
    place = place.trim(),
    startsAt = Timestamp(requireNotNull(startsAt)),
    endsAt = endsAt?.let(::Timestamp),
    repeatsWeekly = repeatsWeekly,
    priceCents = priceCents,
    ownerId = ownerId,
    ownerName = ownerName,
    organizerIds = listOf(ownerId),
    inviteOnly = inviteOnly,
    verifiedOnly = verifiedOnly,
    registrationOpensAt = Timestamp(requireNotNull(registrationOpensAt)),
    registrationClosesAt = Timestamp(requireNotNull(registrationClosesAt)),
    spots = requireNotNull(spots),
    waitingListLimit = waitingListLimit,
    needsLocation = needsLocation,
    answerDays = answerDays,
)
