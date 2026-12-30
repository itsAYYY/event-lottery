package io.github.itsayyy.eventlottery.alerts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.organizing.SwitchRow
import io.github.itsayyy.eventlottery.theme.Lottery

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sheet(onClose: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = Lottery.shapes.sheet,
        containerColor = Lottery.colors.raised,
        contentColor = Lottery.colors.text,
        scrimColor = Color(0x8C140C08),
        dragHandle = null,
    ) {
        content()
    }
}

/** Asks before something that can't be undone. */
@Composable
internal fun AlertQuestionContent(question: AlertQuestion, onYes: () -> Unit, onClose: () -> Unit) {
    val (title, details, yes) = when (question) {
        is AlertQuestion.RefuseEvent -> Triple(R.string.refuse_title, R.string.refuse_details, R.string.button_say_no)
        is AlertQuestion.LeaveDraw -> when (question.loss) {
            HelpResult.GivesUpSpot -> Triple(R.string.give_up_title, R.string.give_up_details, R.string.give_up_yes)
            HelpResult.LeavesUnseenResult -> Triple(R.string.leave_title, R.string.leave_unseen_details, R.string.leave_yes)
            else -> Triple(R.string.leave_title, R.string.leave_details, R.string.leave_yes)
        }
    }
    SheetWords(stringResource(title), stringResource(details, question.row.eventName)) {
        ButtonPair(
            mainShare = 1.5f,
            other = { PageButton(stringResource(R.string.button_go_back), ButtonLook.BlueOutline, onClose) },
            main = { PageButton(stringResource(yes), ButtonLook.Blue, onYes) },
        )
    }
}

/** The one switch for what reaches this phone. */
@Composable
internal fun AlertSettingsContent(isOn: Boolean, onChange: (Boolean) -> Unit, onClose: () -> Unit) {
    SheetWords(stringResource(R.string.alerts_sheet_title), stringResource(R.string.alerts_sheet_details)) {
        SwitchRow(stringResource(R.string.alerts_switch), stringResource(R.string.alerts_switch_details), isOn, onChange)
        Spacer(Modifier.height(20.dp))
        PageButton(stringResource(R.string.button_done), ButtonLook.Blue, onClose, Modifier.fillMaxWidth())
    }
}

@Composable
private fun SheetWords(title: String, details: String, rest: @Composable () -> Unit) {
    val padding = Modifier.padding(start = 20.dp, end = 20.dp, top = 38.dp, bottom = 20.dp)
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().then(padding)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        Text(details, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(20.dp))
        rest()
    }
}
