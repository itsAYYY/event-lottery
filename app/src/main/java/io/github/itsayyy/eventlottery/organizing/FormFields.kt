package io.github.itsayyy.eventlottery.organizing

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.itsayyy.eventlottery.theme.Lottery

// The parts the form is made of. Every one shows its own mistake right under it.

/** What a field is called, with an optional quieter [hint] behind it. */
@Composable
internal fun FieldLabel(text: String, hint: String? = null) {
    val quiet = Lottery.colors.quietText
    Text(
        buildAnnotatedString {
            append(text)
            if (hint != null) withStyle(SpanStyle(quiet, fontWeight = FontWeight.Medium)) { append("  $hint") }
        },
        // The field itself says its name, so a screen reader would hear it twice.
        Modifier.padding(bottom = 6.dp).clearAndSetSemantics {},
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
internal fun Mistake(text: String?) {
    if (text == null) return
    val colors = Lottery.colors
    Row(
        Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            // As big as the letters next to it, also when someone uses larger text.
            Modifier.padding(top = 1.dp).size(with(LocalDensity.current) { 19.sp.toDp() }).background(colors.burgundyText, CircleShape).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            // Only the empty space above and below it is higher than the circle.
            Text("!", Modifier.wrapContentSize(unbounded = true), colors.page, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        Text(text, color = colors.burgundyText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

/** Starts out [lines] high, and grows with what's typed until it's [mostLines] high. */
@Composable
internal fun TextInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    onLeave: () -> Unit,
    example: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    mistake: String? = null,
    lines: Int = 1,
    mostLines: Int = lines,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    prefix: String? = null,
    hides: Boolean = false,
    whenDone: KeyboardActions = KeyboardActions.Default,
) {
    Column(Modifier.fillMaxWidth()) {
        FieldLabel(label, hint)
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = modifier.fillMaxWidth().semantics {
                contentDescription = label
                if (mistake != null) error(mistake)
            }.onLeaving(onLeave),
            textStyle = MaterialTheme.typography.bodyLarge,
            placeholder = { Text(example, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyLarge) },
            prefix = prefix?.let { { Text(it, style = MaterialTheme.typography.bodyLarge) } },
            visualTransformation = if (hides) PasswordVisualTransformation() else VisualTransformation.None,
            isError = mistake != null,
            keyboardOptions = keyboard,
            keyboardActions = whenDone,
            singleLine = mostLines == 1,
            minLines = lines,
            maxLines = mostLines,
            shape = Lottery.shapes.field,
            colors = fieldColors(),
        )
        Mistake(mistake)
    }
}

/** For everything people type in, with or without a label. */
@Composable
internal fun fieldColors(): TextFieldColors {
    val colors = Lottery.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
        errorTextColor = colors.text,
        focusedContainerColor = colors.raised,
        unfocusedContainerColor = colors.raised,
        errorContainerColor = colors.raised,
        focusedBorderColor = colors.blueText,
        unfocusedBorderColor = colors.quietText,
        errorBorderColor = colors.burgundyText,
        focusedPlaceholderColor = colors.quietText,
        unfocusedPlaceholderColor = colors.quietText,
        errorPlaceholderColor = colors.quietText,
        cursorColor = colors.blueText,
        errorCursorColor = colors.blueText,
    )
}

/** Looks like a text field, and opens something to pick from. */
@Composable
internal fun PickInput(
    label: String,
    value: String?,
    empty: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    mistake: String? = null,
) {
    val colors = Lottery.colors
    val shape = Lottery.shapes.field
    Column(modifier) {
        FieldLabel(label)
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(shape)
                .background(colors.raised)
                .border(BorderStroke(1.dp, if (mistake == null) colors.quietText else colors.burgundyText), shape)
                .clickable(role = Role.Button, onClick = onOpen)
                .semantics {
                    contentDescription = label
                    stateDescription = value ?: empty
                    if (mistake != null) error(mistake)
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                value ?: empty,
                Modifier.clearAndSetSemantics {},
                color = if (value == null) colors.quietText else colors.text,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Mistake(mistake)
    }
}

/** A big number with a button on each side. People can also type it. */
@Composable
internal fun NumberInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    onLeave: () -> Unit,
    less: String,
    more: String,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    mistake: String? = null,
    keyboard: KeyboardOptions,
) {
    val colors = Lottery.colors
    val shape = Lottery.shapes.bigField
    Column(Modifier.fillMaxWidth()) {
        FieldLabel(label)
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.raised, shape)
                .border(BorderStroke(1.dp, if (mistake == null) colors.quietText else colors.burgundyText), shape)
                .padding(horizontal = 10.dp, vertical = 13.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            StepButton(less, isMore = false, colors.page, size = 56.dp) { onStep(-1) }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = modifier.width(150.dp).semantics {
                    contentDescription = label
                    if (mistake != null) error(mistake)
                }.onLeaving(onLeave),
                textStyle = MaterialTheme.typography.displayMedium.copy(color = colors.text, textAlign = TextAlign.Center),
                keyboardOptions = keyboard,
                singleLine = true,
                cursorBrush = SolidColor(colors.blueText),
            )
            StepButton(more, isMore = true, colors.page, size = 56.dp) { onStep(1) }
        }
        Mistake(mistake)
    }
}

/** A plus or a minus. */
@Composable
internal fun StepButton(description: String, isMore: Boolean, color: Color, size: Dp, onClick: () -> Unit) {
    val ink = Lottery.colors.blueText
    Box(
        Modifier
            .size(size)
            .clip(Lottery.shapes.field)
            .background(color)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .drawBehind {
                val half = 7.dp.toPx()
                val thickness = 3.dp.toPx()
                drawLine(ink, center - Offset(half, 0f), center + Offset(half, 0f), thickness, StrokeCap.Round)
                if (isMore) drawLine(ink, center - Offset(0f, half), center + Offset(0f, half), thickness, StrokeCap.Round)
            },
    )
}

/** The whole row turns it on and off, not only the switch. */
@Composable
internal fun SwitchRow(title: String, details: String?, isOn: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(isOn, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 64.dp)
            .padding(vertical = 10.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            if (details != null) {
                Text(details, color = Lottery.colors.quietText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
            }
        }
        SwitchDrawing(isOn)
    }
}

@Composable
private fun SwitchDrawing(isOn: Boolean) {
    val colors = Lottery.colors
    val track by animateColorAsState(if (isOn) colors.blueButton else colors.quietText, tween(150), label = "track")
    val left by animateDpAsState(if (isOn) 24.dp else 4.dp, tween(150), label = "knob")
    Box(Modifier.size(52.dp, 32.dp).background(track, CircleShape), Alignment.CenterStart) {
        Box(Modifier.offset { IntOffset(left.roundToPx(), 0) }.size(24.dp).background(Color.White, CircleShape))
    }
}

/** Runs [onLeave] when someone was in this field and goes somewhere else. */
@Composable
private fun Modifier.onLeaving(onLeave: () -> Unit): Modifier {
    var wasHere by remember { mutableStateOf(false) }
    return onFocusChanged { focus ->
        if (wasHere && !focus.isFocused) onLeave()
        wasHere = focus.isFocused
    }
}
