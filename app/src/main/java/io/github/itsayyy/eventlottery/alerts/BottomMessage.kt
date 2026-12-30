package io.github.itsayyy.eventlottery.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.theme.Lottery

/** A few words at the bottom of the screen, with one thing to do about them. Whoever shows it takes it away again. */
@Composable
fun BottomMessage(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val colors = Lottery.colors
    Row(
        modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .background(colors.text, Lottery.shapes.button)
            .heightIn(min = 56.dp)
            .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).padding(vertical = 6.dp), color = colors.page, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        if (action != null) {
            TextButton(onAction) {
                Text(action, color = colors.page, style = MaterialTheme.typography.labelLarge, textDecoration = TextDecoration.Underline)
            }
        }
    }
}
