package io.github.itsayyy.eventlottery.alerts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.organizing.SwitchRow
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.PageSides
import io.github.itsayyy.eventlottery.theme.Lottery

/** What to ask before something that can't be undone. */
@Composable
internal fun AlertQuestion.words(): Ask {
    val (title, details, yes) = when (this) {
        is AlertQuestion.RefuseEvent -> Triple(R.string.refuse_title, R.string.refuse_details, R.string.button_say_no)
        is AlertQuestion.LeaveDraw -> when (loss) {
            HelpResult.GivesUpSpot -> Triple(R.string.give_up_title, R.string.give_up_details, R.string.give_up_yes)
            HelpResult.LeavesUnseenResult -> Triple(R.string.leave_title, R.string.leave_unseen_details, R.string.leave_yes)
            else -> Triple(R.string.leave_title, R.string.leave_details, R.string.leave_yes)
        }
    }
    return Ask(stringResource(title), stringResource(details, row.eventName), stringResource(yes), stringResource(R.string.button_go_back))
}

/** The one switch for what reaches this phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlertSettingsSheet(isOn: Boolean, onChange: (Boolean) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = Lottery.shapes.sheet,
        containerColor = Lottery.colors.raised,
        contentColor = Lottery.colors.text,
        scrimColor = Color(0x8C140C08),
        dragHandle = null,
    ) {
        AlertSettingsContent(isOn, onChange, onClose)
    }
}

@Composable
internal fun AlertSettingsContent(isOn: Boolean, onChange: (Boolean) -> Unit, onClose: () -> Unit) {
    val type = MaterialTheme.typography
    val sides = Modifier.padding(start = PageSides, end = PageSides, top = 28.dp, bottom = 20.dp)
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().then(sides)) {
        Text(stringResource(R.string.alerts_sheet_title), Modifier.semantics { heading() }, style = type.headlineMedium)
        Text(stringResource(R.string.alerts_sheet_details), Modifier.padding(top = 8.dp, bottom = 12.dp), style = type.bodyLarge)
        SwitchRow(stringResource(R.string.alerts_switch), stringResource(R.string.alerts_switch_details), isOn, onChange)
        PageButton(stringResource(R.string.button_done), ButtonLook.Blue, onClose, Modifier.fillMaxWidth().padding(top = 20.dp))
    }
}
