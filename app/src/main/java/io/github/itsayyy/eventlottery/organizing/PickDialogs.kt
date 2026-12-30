package io.github.itsayyy.eventlottery.organizing

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** The phone's own kind of calendar. Days before [earliest] can't be picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickDay(chosen: LocalDate?, earliest: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = chosen?.asPickerDay(),
        initialDisplayedMonthMillis = (chosen ?: earliest).asPickerDay(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = pickedDay(utcTimeMillis) >= earliest
            override fun isSelectableYear(year: Int) = year >= earliest.year
        },
    )
    // Android's own window for this is 360 dp wide on every phone, so on a small one its sides are cut off.
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.padding(16.dp), Alignment.Center) {
            val density = LocalDensity.current
            val zoom = (maxWidth / CALENDAR_WIDTH).coerceAtMost(1f)
            CompositionLocalProvider(LocalDensity provides Density(density.density * zoom, density.fontScale)) {
                Surface(Modifier.width(CALENDAR_WIDTH), Lottery.shapes.bar, Lottery.colors.raised) {
                    Column {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                            DatePicker(state, showModeToggle = false)
                        }
                        Row(Modifier.align(Alignment.End).padding(end = 12.dp, bottom = 12.dp)) {
                            DialogButton(R.string.button_cancel, onClose)
                            DialogButton(R.string.button_choose) {
                                state.selectedDateMillis?.let { onPick(pickedDay(it)) }
                                onClose()
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickTime(chosen: LocalTime?, onPick: (LocalTime) -> Unit, onClose: () -> Unit) {
    val start = chosen ?: LocalTime.of(18, 0)
    // The rest of the app writes AM and PM too.
    val state = rememberTimePickerState(start.hour, start.minute, is24Hour = false)
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            DialogButton(R.string.button_choose) {
                onPick(LocalTime.of(state.hour, state.minute))
                onClose()
            }
        },
        dismissButton = { DialogButton(R.string.button_cancel, onClose) },
        text = {
            val colors = Lottery.colors
            val density = LocalDensity.current
            // The boxes around the numbers never grow, so numbers that are already huge can't grow much either.
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
                Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.Center) {
                    TimePicker(
                        state,
                        colors = TimePickerDefaults.colors(
                            clockDialColor = colors.page,
                            timeSelectorUnselectedContainerColor = colors.page,
                            periodSelectorSelectedContainerColor = colors.blueButton,
                            periodSelectorSelectedContentColor = colors.onBlueButton,
                        ),
                    )
                }
            }
        },
        shape = Lottery.shapes.bar,
    )
}

private val CALENDAR_WIDTH = 360.dp

@Composable
private fun DialogButton(text: Int, onClick: () -> Unit) {
    TextButton(onClick) {
        Text(stringResource(text), color = Lottery.colors.blueText, style = MaterialTheme.typography.labelLarge)
    }
}

/** The calendar counts days in UTC, wherever the phone is. */
private fun LocalDate.asPickerDay(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun pickedDay(utcTimeMillis: Long): LocalDate = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
