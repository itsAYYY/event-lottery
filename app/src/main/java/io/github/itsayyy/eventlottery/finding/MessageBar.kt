package io.github.itsayyy.eventlottery.finding

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlinx.coroutines.delay

/** Something that just happened, and maybe a way to undo it. */
class Message(@StringRes val text: Int, @StringRes val action: Int? = null, val onAction: () -> Unit = {})

/** Shows [message] for a few seconds, then calls [onGone]. People who need more time get it from their phone's settings. */
@Composable
internal fun MessageBar(message: Message?, onGone: () -> Unit, modifier: Modifier = Modifier) {
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        val usual = 6_000L
        delay(accessibility?.calculateRecommendedTimeoutMillis(usual, containsText = true, containsControls = message.action != null) ?: usual)
        onGone()
    }
    AnimatedContent(
        message,
        modifier,
        transitionSpec = { (fadeIn() + slideInVertically { it / 2 }) togetherWith fadeOut() },
        label = "message",
    ) { shown ->
        if (shown != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .background(Lottery.colors.text, Lottery.shapes.button)
                    .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Text(stringResource(shown.text), Modifier.weight(1f), color = Lottery.colors.page, style = MaterialTheme.typography.labelLarge)
                shown.action?.let { action ->
                    TextButton(
                        onClick = {
                            shown.onAction()
                            onGone()
                        },
                    ) {
                        Text(
                            stringResource(action),
                            color = Lottery.colors.page,
                            style = MaterialTheme.typography.labelLarge,
                            textDecoration = TextDecoration.Underline,
                        )
                    }
                }
            }
        }
    }
}
