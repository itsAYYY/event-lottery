package io.github.itsayyy.eventlottery.finding

import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Event
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// How the app writes dates, times, prices and numbers. All of it is in English, so the format is too.

private val weekday = DateTimeFormatter.ofPattern("EEEE", Locale.US)
private val shortDay = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val longDay = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US)
private val time = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

fun numberText(number: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(number)

/** Like $15 or $7.50. */
fun priceText(cents: Int): String {
    val dollars = "$" + numberText(cents / 100)
    return if (cents % 100 == 0) dollars else dollars + String.format(Locale.US, ".%02d", cents % 100)
}

/** Like "9:00 AM". */
fun Instant.timeText(zone: ZoneId = ZoneId.systemDefault()): String = time.format(atZone(zone))

/** Like "Monday, Jan 4". */
fun Instant.dayText(zone: ZoneId = ZoneId.systemDefault()): String = longDay.format(atZone(zone))

/** Like "Jan 4". */
fun Instant.monthDayText(zone: ZoneId = ZoneId.systemDefault()): String = shortDay.format(atZone(zone))

/** Like "Monday" when that can only mean the next one, and "Jan 20" after that. */
fun Instant.shortDayText(now: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
    val daysAway = Duration.between(now.atZone(zone).toLocalDate().atStartOfDay(), atZone(zone).toLocalDate().atStartOfDay()).toDays()
    return (if (daysAway < 7) weekday else shortDay).format(atZone(zone))
}

/** How long something still takes, in the biggest unit that fits. */
data class TimeLeft(val amount: Int, @PluralsRes val unit: Int)

fun timeLeft(now: Instant, until: Instant): TimeLeft {
    val left = Duration.between(now, until)
    return when {
        left.toDays() >= 1 -> TimeLeft(left.toDays().toInt(), R.plurals.days)
        left.toHours() >= 1 -> TimeLeft(left.toHours().toInt(), R.plurals.hours)
        // Zero minutes would read as closed, and it isn't yet.
        else -> TimeLeft(left.toMinutes().toInt().coerceAtLeast(1), R.plurals.minutes)
    }
}

@Composable
fun TimeLeft.text(): String = pluralStringResource(unit, amount, numberText(amount))

/** Like "4 days ago" or "Just now". */
@Composable
fun Instant.agoText(now: Instant): String =
    if (Duration.between(this, now).toMinutes() < 1) stringResource(R.string.just_now) else stringResource(R.string.time_ago, timeLeft(this, now).text())

@Composable
fun spotsText(spots: Int): String = pluralStringResource(R.plurals.spots, spots, numberText(spots))

/** Like "Monday, Jan 4 at 9:00 AM". */
@Composable
fun Instant.dayAndTimeText(): String = stringResource(R.string.day_at_time, dayText(), timeText())

/** The day on an event's card, like "Friday, Jan 22" or "Mondays from Jan 11". */
@Composable
fun Event.dayText(): String {
    val start = startsAt.toDate().toInstant()
    if (!repeatsWeekly) return start.dayText()
    val local = start.atZone(ZoneId.systemDefault())
    return stringResource(R.string.weekly_from, weekday.format(local), shortDay.format(local))
}

/** Keeps something short together, like "7:00 PM", so a line never ends in the middle of it. */
fun String.onOneLine(): String = replace(' ', '\u00A0')

fun Event.timeText(): String = startsAt.toDate().toInstant().timeText()
