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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.theme.Lottery

/**
 * Narrows a list down while it's on, like "Waiting on the draw". It's blue then. When [text] is too short to mean
 * anything by itself, like an M for Monday, [spokenAs] is what a screen reader says. [sides] is the room next to it.
 */
@Composable
fun Chip(
    text: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    spokenAs: String? = null,
    sides: Dp = 16.dp,
) {
    val colors = Lottery.colors
    val shape = Lottery.shapes.field
    Box(
        modifier
            .clip(shape)
            .background(if (isOn) colors.blueButton else colors.raised)
            .border(1.5.dp, if (isOn) colors.blueButton else colors.line, shape)
            .toggleable(isOn, role = Role.Checkbox, onValueChange = onChange)
            .then(if (spokenAs == null) Modifier else Modifier.semantics { contentDescription = spokenAs })
            .heightIn(min = 48.dp)
            .padding(horizontal = sides, vertical = 8.dp),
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
