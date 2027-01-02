package io.github.itsayyy.eventlottery.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.theme.Lottery

/** Narrows a list down while it's on, like "Waiting on the draw". It's blue then. */
@Composable
fun Chip(text: String, isOn: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = Lottery.colors
    val shape = Lottery.shapes.field
    Box(
        modifier
            .clip(shape)
            .background(if (isOn) colors.blueButton else colors.raised)
            .border(1.5.dp, if (isOn) colors.blueButton else colors.line, shape)
            .toggleable(isOn, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Alignment.Center,
    ) {
        Text(text, color = if (isOn) colors.onBlueButton else colors.text, style = MaterialTheme.typography.labelLarge)
    }
}

/** One of a few small choices. Put them in something with `Modifier.selectableGroup()`. The chosen one is blue. */
@Composable
fun ChoiceChip(text: String, isChosen: Boolean, onChoose: () -> Unit) {
    val colors = Lottery.colors
    val shape = Lottery.shapes.field
    Box(
        Modifier
            .clip(shape)
            .background(if (isChosen) colors.blueButton else colors.raised)
            .then(if (isChosen) Modifier else Modifier.border(1.dp, colors.quietText, shape))
            .selectable(isChosen, role = Role.RadioButton, onClick = onChoose)
            .heightIn(min = 48.dp)
            .padding(horizontal = 18.dp),
        Alignment.Center,
    ) {
        Text(text, color = if (isChosen) colors.onBlueButton else colors.text, style = MaterialTheme.typography.labelLarge)
    }
}
