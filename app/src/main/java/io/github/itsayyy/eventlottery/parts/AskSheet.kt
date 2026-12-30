package io.github.itsayyy.eventlottery.parts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.theme.Lottery

/**
 * A question to answer before going on. [yes] is the main button. Give it [ButtonLook.Dark] when it deletes or
 * removes something. [later] is a third way out, for when [no] does something as well.
 */
data class Ask(
    val title: String,
    val details: String,
    val yes: String,
    val no: String,
    val look: ButtonLook = ButtonLook.Blue,
    val later: String? = null,
)

/** [onClose] also runs when someone taps next to the sheet, slides it away or goes back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskSheet(ask: Ask, onYes: () -> Unit, onClose: () -> Unit, onNo: () -> Unit = onClose) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = Lottery.shapes.sheet,
        containerColor = Lottery.colors.raised,
        contentColor = Lottery.colors.text,
        scrimColor = Color(0x8C140C08),
        dragHandle = null,
    ) {
        AskContent(ask, onYes, onNo, onClose)
    }
}

@Composable
internal fun AskContent(ask: Ask, onYes: () -> Unit, onNo: () -> Unit, onLater: () -> Unit) {
    val type = MaterialTheme.typography
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = PageSides, end = PageSides, top = 28.dp, bottom = 20.dp)) {
        Text(ask.title, Modifier.semantics { heading() }, style = type.headlineMedium)
        Text(ask.details, Modifier.padding(top = 8.dp, bottom = 20.dp), style = type.bodyLarge)
        ButtonPair(
            mainShare = 1.5f,
            other = { PageButton(ask.no, ButtonLook.BlueOutline, onNo) },
            main = { PageButton(ask.yes, ask.look, onYes) },
        )
        if (ask.later != null) {
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onLater), Alignment.Center) {
                Text(ask.later, style = type.labelLarge)
            }
        }
    }
}
