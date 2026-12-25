package io.github.itsayyy.eventlottery.organizing

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            DialogButton(R.string.button_choose) {
                state.selectedDateMillis?.let { onPick(pickedDay(it)) }
                onClose()
            }
        },
        dismissButton = { DialogButton(R.string.button_cancel, onClose) },
        shape = Lottery.shapes.bar,
    ) {
        DatePicker(state, showModeToggle = false)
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
            Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.Center) { TimePicker(state) }
        },
        shape = Lottery.shapes.bar,
    )
}

@Composable
private fun DialogButton(text: Int, onClick: () -> Unit) {
    TextButton(onClick) {
        Text(stringResource(text), color = Lottery.colors.blueText, style = MaterialTheme.typography.labelLarge)
    }
}

/** The calendar counts days in UTC, wherever the phone is. */
private fun LocalDate.asPickerDay(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun pickedDay(utcTimeMillis: Long): LocalDate = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
