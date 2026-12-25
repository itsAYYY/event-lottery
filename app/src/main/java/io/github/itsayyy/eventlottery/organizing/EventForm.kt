package io.github.itsayyy.eventlottery.organizing

import io.github.itsayyy.eventlottery.data.Event
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** What the organizer sees and types. [toDraft] turns the days and times into exact moments. */
@Serializable
data class EventForm(
    val name: String = "",
    val description: String = "",
    @Serializable(DateAsText::class) val date: LocalDate? = null,
    @Serializable(TimeAsText::class) val time: LocalTime? = null,
    val place: String = "",
    /** In dollars, like "7.50". Empty when it's free. */
    val price: String = "",
    val spots: String = "20",
    @Serializable(DateAsText::class) val opensOn: LocalDate? = null,
    /** The last day to join. */
    @Serializable(DateAsText::class) val closesOn: LocalDate? = null,
    val answerDays: Int = 3,
    val inviteOnly: Boolean = false,
    val needsLocation: Boolean = false,
    val verifiedOnly: Boolean = false,
    val hasLimit: Boolean = false,
    val limit: String = "",
)

/** The four short screens that make up the form, in order. */
enum class FormStep { About, WhenAndWhere, WhoGetsIn, Extras }

/** Everything that can have a mistake in it, from the top of the first step to the bottom of the last. */
enum class Field(val step: FormStep) {
    Name(FormStep.About),
    Description(FormStep.About),
    Date(FormStep.WhenAndWhere),
    Time(FormStep.WhenAndWhere),
    Place(FormStep.WhenAndWhere),
    Price(FormStep.WhenAndWhere),
    Spots(FormStep.WhoGetsIn),
    Opens(FormStep.WhoGetsIn),
    Closes(FormStep.WhoGetsIn),
    AnswerDays(FormStep.WhoGetsIn),
    Limit(FormStep.Extras),
}

/** Joining opens when its first day begins and closes when its last day ends. */
fun EventForm.toDraft(zone: ZoneId) = EventDraft(
    name = name,
    description = description,
    place = place,
    startsAt = if (date != null && time != null) date.atTime(time).atZone(zone).toInstant() else null,
    priceCents = priceInCents(price),
    inviteOnly = inviteOnly,
    verifiedOnly = verifiedOnly,
    registrationOpensAt = opensOn?.atStartOfDay(zone)?.toInstant(),
    registrationClosesAt = closesOn?.plusDays(1)?.atStartOfDay(zone)?.toInstant(),
    spots = spots.toIntOrNull(),
    // Turned on without a number is a mistake, not the same as no limit.
    waitingListLimit = if (hasLimit) limit.toIntOrNull() ?: 0 else null,
    needsLocation = needsLocation,
    answerDays = answerDays,
)

/** The form filled in with an event that already exists. */
fun Event.toForm(zone: ZoneId): EventForm {
    val start = startsAt.toInstant().atZone(zone)
    return EventForm(
        name = name,
        description = description,
        date = start.toLocalDate(),
        time = start.toLocalTime(),
        place = place,
        price = if (priceCents == 0) "" else BigDecimal(priceCents).movePointLeft(2).toPlainString().removeSuffix(".00"),
        spots = spots.toString(),
        opensOn = registrationOpensAt.toInstant().atZone(zone).toLocalDate(),
        // It closes when the last day ends, which is already the next day.
        closesOn = registrationClosesAt.toInstant().minusMillis(1).atZone(zone).toLocalDate(),
        answerDays = answerDays,
        inviteOnly = inviteOnly,
        needsLocation = needsLocation,
        verifiedOnly = verifiedOnly,
        hasLimit = waitingListLimit != null,
        limit = waitingListLimit?.toString().orEmpty(),
    )
}

/** The first mistake in each field. [event] is the one being changed, or null for a new one. */
fun EventForm.problems(now: Instant, zone: ZoneId, event: Event? = null): Map<Field, DraftProblem> {
    val draft = toDraft(zone)
    val found = if (event == null) draft.problems(now) else draft.problemsChanging(event, now)
    return buildMap {
        found.sorted().forEach { problem -> fieldsOf(problem).forEach { putIfAbsent(it, problem) } }
        // Without a time there's no exact moment to check, but a day can be over by itself.
        val today = now.atZone(zone).toLocalDate()
        if (time == null && date != null && date < today) put(Field.Date, DraftProblem.StartsInThePast)
    }
}

private fun EventForm.fieldsOf(problem: DraftProblem): List<Field> = when (problem) {
    DraftProblem.NameMissing, DraftProblem.NameTooLong -> listOf(Field.Name)
    DraftProblem.DescriptionTooLong -> listOf(Field.Description)
    DraftProblem.PlaceMissing, DraftProblem.PlaceTooLong -> listOf(Field.Place)
    DraftProblem.StartMissing -> listOfNotNull(Field.Date.takeIf { date == null }, Field.Time.takeIf { time == null })
    DraftProblem.StartsInThePast, DraftProblem.EndsBeforeItStarts -> listOf(Field.Date)
    DraftProblem.PriceBelowZero -> listOf(Field.Price)
    DraftProblem.RegistrationOpeningMissing, DraftProblem.RegistrationClosesBeforeItOpens -> listOf(Field.Opens)
    DraftProblem.RegistrationClosingMissing,
    DraftProblem.RegistrationClosesAfterTheStart,
    DraftProblem.RegistrationAlreadyOver,
    -> listOf(Field.Closes)
    DraftProblem.SpotsMissing, DraftProblem.SpotsOutOfRange, DraftProblem.SpotsAlreadyTaken -> listOf(Field.Spots)
    DraftProblem.WaitingListLimitBelowOne, DraftProblem.WaitingListLimitBelowSpots -> listOf(Field.Limit)
    DraftProblem.AnswerDaysOutOfRange, DraftProblem.AnswerDaysAlreadyPromised -> listOf(Field.AnswerDays)
}

/** Whether nothing was filled in yet. That only becomes a mistake once the organizer tries to go on. */
internal fun EventForm.isEmpty(field: Field): Boolean = when (field) {
    Field.Name -> name.isBlank()
    Field.Description -> description.isBlank()
    Field.Date -> date == null
    Field.Time -> time == null
    Field.Place -> place.isBlank()
    Field.Price -> price.isBlank()
    Field.Spots -> spots.isBlank()
    Field.Opens -> opensOn == null
    Field.Closes -> closesOn == null
    Field.AnswerDays -> false
    Field.Limit -> limit.isBlank()
}

/** The price after typing, or null when that can't be a price. Some keyboards only have a comma. */
internal fun typedPrice(typed: String): String? = typed.replace(',', '.').takeIf(price::matches)

/** The number after typing, or null when that can't be one. */
internal fun typedNumber(typed: String): String? = typed.takeIf(smallNumber::matches)

private val price = Regex("""\d{0,4}(\.\d{0,2})?""")
private val smallNumber = Regex("""\d{0,5}""")

private fun priceInCents(price: String): Int = price.toBigDecimalOrNull()?.movePointRight(2)?.toInt() ?: 0

private object DateAsText : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("date", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

private object TimeAsText : KSerializer<LocalTime> {
    override val descriptor = PrimitiveSerialDescriptor("time", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalTime) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalTime = LocalTime.parse(decoder.decodeString())
}
