package io.github.itsayyy.eventlottery.organizing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What someone can do in the form, whether they're creating an event or changing one. */
class FormTaps(
    val onChange: (Field, EventForm.() -> EventForm) -> Unit,
    val onSwitch: (EventForm.() -> EventForm) -> Unit,
    val onLeaveField: (Field) -> Unit,
    val onNext: () -> Unit,
    val onBack: () -> Unit,
    /** The page has scrolled to a mistake. */
    val onJumped: () -> Unit,
)

/** Finds a field on the screen, to scroll to a mistake in it. */
@Stable
internal class FieldPlaces {
    private val places = Field.entries.associateWith { BringIntoViewRequester() }
    private val focus = Field.entries.associateWith { FocusRequester() }

    fun place(field: Field): Modifier = Modifier.bringIntoViewRequester(places.getValue(field))

    fun typing(field: Field): Modifier = Modifier.focusRequester(focus.getValue(field))

    suspend fun goTo(field: Field) {
        // The days and the time open a window of their own, so there's nothing to type in.
        if (field !in PICKED) focus.getValue(field).requestFocus()
        places.getValue(field).bringIntoView()
    }

    private companion object {
        val PICKED = setOf(Field.Date, Field.Time, Field.Opens, Field.Closes, Field.AnswerDays)
    }
}

/** One of the four steps. */
@Composable
internal fun FormStepContent(
    step: FormStep,
    form: EventForm,
    problems: Map<Field, DraftProblem>,
    today: LocalDate,
    places: FieldPlaces,
    taps: FormTaps,
    modifier: Modifier = Modifier,
) {
    val mistake: @Composable (Field) -> String? = { field -> problems[field]?.text(field, form) }
    Column(modifier, Arrangement.spacedBy(16.dp)) {
        when (step) {
            FormStep.About -> About(form, mistake, places, taps)
            FormStep.WhenAndWhere -> WhenAndWhere(form, mistake, today, places, taps)
            FormStep.WhoGetsIn -> WhoGetsIn(form, mistake, today, places, taps)
            FormStep.Extras -> Extras(form, mistake, places, taps)
        }
    }
}

@Composable
private fun StepTitle(text: Int) =
    Text(stringResource(text), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)

@Composable
private fun About(form: EventForm, mistake: @Composable (Field) -> String?, places: FieldPlaces, taps: FormTaps) {
    StepTitle(R.string.create_about)
    TextInput(
        label = stringResource(R.string.field_name),
        value = form.name,
        onChange = { typed -> taps.onChange(Field.Name) { copy(name = typed.onOneLine().take(EventLimits.NAME_LENGTH)) } },
        onLeave = { taps.onLeaveField(Field.Name) },
        example = stringResource(R.string.field_name_example),
        modifier = places.place(Field.Name).then(places.typing(Field.Name)),
        mistake = mistake(Field.Name),
        mostLines = 3,
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
    )
    TextInput(
        label = stringResource(R.string.field_description),
        value = form.description,
        onChange = { typed -> taps.onChange(Field.Description) { copy(description = typed.take(EventLimits.DESCRIPTION_LENGTH)) } },
        onLeave = { taps.onLeaveField(Field.Description) },
        example = stringResource(R.string.field_description_example),
        modifier = places.place(Field.Description).then(places.typing(Field.Description)),
        hint = stringResource(R.string.field_optional),
        mistake = mistake(Field.Description),
        lines = 4,
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
    )
}

@Composable
private fun WhenAndWhere(form: EventForm, mistake: @Composable (Field) -> String?, today: LocalDate, places: FieldPlaces, taps: FormTaps) {
    StepTitle(R.string.create_when)
    TwoFields(
        first = { width ->
            DayInput(Field.Date, R.string.field_date, form.date, today, mistake, taps, places.place(Field.Date).then(width)) { copy(date = it) }
        },
        second = { width -> TimeInput(form.time, mistake(Field.Time), taps, places.place(Field.Time).then(width)) },
        firstShare = 1.25f,
    )
    TextInput(
        label = stringResource(R.string.field_place),
        value = form.place,
        onChange = { typed -> taps.onChange(Field.Place) { copy(place = typed.onOneLine().take(EventLimits.PLACE_LENGTH)) } },
        onLeave = { taps.onLeaveField(Field.Place) },
        example = stringResource(R.string.field_place_example),
        modifier = places.place(Field.Place).then(places.typing(Field.Place)),
        mistake = mistake(Field.Place),
        mostLines = 3,
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
    )
    TextInput(
        label = stringResource(R.string.field_price),
        value = form.price,
        onChange = { typed -> typedPrice(typed)?.let { taps.onChange(Field.Price) { copy(price = it) } } },
        onLeave = { taps.onLeaveField(Field.Price) },
        example = stringResource(R.string.field_price_empty),
        modifier = places.place(Field.Price).then(places.typing(Field.Price)),
        hint = stringResource(R.string.field_price_hint),
        mistake = mistake(Field.Price),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        // Nobody types the dollar sign, so it shows itself once there's a number.
        prefix = if (form.price.isEmpty()) null else "$",
    )
}

@Composable
private fun WhoGetsIn(form: EventForm, mistake: @Composable (Field) -> String?, today: LocalDate, places: FieldPlaces, taps: FormTaps) {
    StepTitle(R.string.create_who)
    NumberInput(
        label = stringResource(R.string.field_spots),
        value = form.spots,
        onChange = { typed -> typedNumber(typed)?.let { taps.onChange(Field.Spots) { copy(spots = it) } } },
        onLeave = { taps.onLeaveField(Field.Spots) },
        less = stringResource(R.string.spots_less),
        more = stringResource(R.string.spots_more),
        onStep = { step ->
            taps.onChange(Field.Spots) { copy(spots = ((spots.toIntOrNull() ?: 0) + step).coerceIn(EventLimits.spots).toString()) }
        },
        modifier = places.place(Field.Spots).then(places.typing(Field.Spots)),
        mistake = mistake(Field.Spots),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
    )
    TwoFields(
        first = { width ->
            DayInput(Field.Opens, R.string.field_opens, form.opensOn, today, mistake, taps, places.place(Field.Opens).then(width)) { copy(opensOn = it) }
        },
        second = { width ->
            DayInput(Field.Closes, R.string.field_closes, form.closesOn, today, mistake, taps, places.place(Field.Closes).then(width)) { copy(closesOn = it) }
        },
    )
    Column(places.place(Field.AnswerDays)) {
        val isTight = isTight()
        val label = @Composable { width: Modifier ->
            Text(stringResource(R.string.field_answer_days), width, style = MaterialTheme.typography.labelLarge)
        }
        if (isTight) label(Modifier.padding(bottom = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!isTight) label(Modifier.weight(1f))
            val change = { step: Int ->
                taps.onChange(Field.AnswerDays) { copy(answerDays = (answerDays + step).coerceIn(EventLimits.answerDays)) }
                taps.onLeaveField(Field.AnswerDays)
            }
            StepButton(stringResource(R.string.days_less), isMore = false, Lottery.colors.raised, size = 48.dp) { change(-1) }
            Text(
                pluralStringResource(R.plurals.days, form.answerDays, numberText(form.answerDays)),
                Modifier.widthIn(min = 70.dp),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
            )
            StepButton(stringResource(R.string.days_more), isMore = true, Lottery.colors.raised, size = 48.dp) { change(1) }
        }
        Mistake(mistake(Field.AnswerDays))
    }
}

@Composable
private fun Extras(form: EventForm, mistake: @Composable (Field) -> String?, places: FieldPlaces, taps: FormTaps) {
    StepTitle(R.string.create_extras)
    Column {
        SwitchRow(stringResource(R.string.switch_private), stringResource(R.string.switch_private_details), form.inviteOnly) {
            taps.onSwitch { copy(inviteOnly = it) }
        }
        HorizontalDivider(color = Lottery.colors.line)
        SwitchRow(stringResource(R.string.switch_location), stringResource(R.string.switch_location_details), form.needsLocation) {
            taps.onSwitch { copy(needsLocation = it) }
        }
        HorizontalDivider(color = Lottery.colors.line)
        SwitchRow(stringResource(R.string.switch_verified), stringResource(R.string.switch_verified_details), form.verifiedOnly) {
            taps.onSwitch { copy(verifiedOnly = it) }
        }
        HorizontalDivider(color = Lottery.colors.line)
        SwitchRow(stringResource(R.string.switch_limit), stringResource(R.string.switch_limit_details), form.hasLimit) {
            taps.onSwitch { copy(hasLimit = it) }
        }
    }
    if (form.hasLimit) {
        TextInput(
            label = stringResource(R.string.field_limit),
            value = form.limit,
            onChange = { typed -> typedNumber(typed)?.let { taps.onChange(Field.Limit) { copy(limit = it) } } },
            onLeave = { taps.onLeaveField(Field.Limit) },
            example = stringResource(R.string.field_limit_example),
            modifier = places.place(Field.Limit).then(places.typing(Field.Limit)),
            mistake = mistake(Field.Limit),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        )
    }
}

/** Next to each other, or under each other when there's no room for that. Both get the width they should have. */
@Composable
private fun TwoFields(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit, firstShare: Float = 1f) {
    if (isTight()) {
        first(Modifier.fillMaxWidth())
        second(Modifier.fillMaxWidth())
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            first(Modifier.weight(firstShare))
            second(Modifier.weight(1f))
        }
    }
}

/** Whether the phone is so narrow, or its text so large, that a day would break over two lines in half the width. */
@Composable
private fun isTight(): Boolean {
    val density = LocalDensity.current
    val width = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    return width / density.fontScale < 280.dp
}

/** Names and places can take up more than one line on the screen, but there's never a line break in them. */
private fun String.onOneLine() = replace('\n', ' ')

@Composable
private fun DayInput(
    field: Field,
    label: Int,
    day: LocalDate?,
    today: LocalDate,
    mistake: @Composable (Field) -> String?,
    taps: FormTaps,
    modifier: Modifier,
    change: EventForm.(LocalDate) -> EventForm,
) {
    var isPicking by rememberSaveable { mutableStateOf(false) }
    PickInput(
        label = stringResource(label),
        value = day?.let(shortDay::format),
        empty = stringResource(R.string.field_date_empty),
        onOpen = { isPicking = true },
        modifier = modifier,
        mistake = mistake(field),
    )
    if (isPicking) {
        PickDay(
            chosen = day,
            earliest = today,
            onPick = {
                taps.onChange(field) { change(it) }
                taps.onLeaveField(field)
            },
            onClose = { isPicking = false },
        )
    }
}

@Composable
private fun TimeInput(time: LocalTime?, mistake: String?, taps: FormTaps, modifier: Modifier) {
    var isPicking by rememberSaveable { mutableStateOf(false) }
    PickInput(
        label = stringResource(R.string.field_time),
        value = time?.text(),
        empty = stringResource(R.string.field_time_empty),
        onOpen = { isPicking = true },
        modifier = modifier,
        mistake = mistake,
    )
    if (isPicking) {
        PickTime(
            chosen = time,
            onPick = {
                taps.onChange(Field.Time) { copy(time = it) }
                taps.onLeaveField(Field.Time)
            },
            onClose = { isPicking = false },
        )
    }
}

/** Like "Thu, Jan 28", which still fits when two days are next to each other. */
private val shortDay = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

/** Written like every other time in the app, like "7:00 PM". */
internal fun LocalTime.text(): String = clock.format(this)

private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

/** Says what's wrong and what to do about it. */
@Composable
internal fun DraftProblem.text(field: Field, form: EventForm): String = when (this) {
    DraftProblem.NameMissing -> stringResource(R.string.mistake_name)
    DraftProblem.NameTooLong, DraftProblem.DescriptionTooLong, DraftProblem.PlaceTooLong -> stringResource(R.string.mistake_too_long)
    DraftProblem.PlaceMissing -> stringResource(R.string.mistake_place)
    DraftProblem.StartMissing -> stringResource(if (field == Field.Time) R.string.mistake_time else R.string.mistake_date)
    DraftProblem.StartsInThePast, DraftProblem.RegistrationAlreadyOver -> stringResource(R.string.mistake_past)
    DraftProblem.RegistrationOpeningMissing -> stringResource(R.string.mistake_opens)
    DraftProblem.RegistrationClosesBeforeItOpens -> stringResource(R.string.mistake_opens_late)
    DraftProblem.RegistrationClosingMissing -> stringResource(R.string.mistake_closes)
    DraftProblem.RegistrationClosesAfterTheStart -> stringResource(R.string.mistake_closes_late)
    DraftProblem.SpotsMissing, DraftProblem.SpotsOutOfRange ->
        stringResource(R.string.mistake_spots, EventLimits.spots.first, EventLimits.spots.last)
    DraftProblem.SpotsAlreadyTaken -> stringResource(R.string.mistake_spots_taken)
    DraftProblem.WaitingListLimitBelowOne -> stringResource(R.string.mistake_limit)
    DraftProblem.WaitingListLimitBelowSpots -> stringResource(R.string.mistake_limit_low, form.spots)
    DraftProblem.AnswerDaysAlreadyPromised -> stringResource(R.string.mistake_answer_days)
    // The form can't get into these by itself.
    DraftProblem.EndsBeforeItStarts, DraftProblem.PriceBelowZero, DraftProblem.AnswerDaysOutOfRange -> stringResource(R.string.mistake_other)
}
