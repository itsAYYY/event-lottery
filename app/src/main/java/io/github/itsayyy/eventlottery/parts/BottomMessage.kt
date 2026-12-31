package io.github.itsayyy.eventlottery.parts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlinx.coroutines.delay

/** A few words at the bottom of the screen, like "Saved.", that go away by themselves. */
class BottomMessage internal constructor(val text: String, val action: String?, val onAction: () -> Unit)

/**
 * The message at the bottom, one for the whole app. It stays when another screen opens, so a screen can say
 * something and close itself. Get it with `LocalBottomMessages.current`. [Page] and [ListPage] show it.
 */
@Stable
class BottomMessages {
    var current by mutableStateOf<BottomMessage?>(null)
        private set

    /** Replaces the one that's there. [action] is a button like "Undo", which also closes the message. */
    fun show(text: String, action: String? = null, onAction: () -> Unit = {}) {
        current = BottomMessage(text, action, onAction)
    }

    fun hide() {
        current = null
    }
}

val LocalBottomMessages = staticCompositionLocalOf { BottomMessages() }

/**
 * Takes each message away once people had time to read it. The app has one, around all its screens. Otherwise a
 * message would wait on a screen that doesn't show it, and come back later when it isn't true any more.
 */
@Composable
fun BottomMessageTimer(messages: BottomMessages) {
    val message = messages.current
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        // Some people need longer to read it, or to get to the button. Android knows how long.
        val time = accessibility?.calculateRecommendedTimeoutMillis(6_000, containsText = true, containsControls = message.action != null)
        delay(time ?: 6_000)
        if (messages.current === message) messages.hide()
    }
}

/** For a screen that doesn't use [Page]. */
@Composable
fun BottomMessageArea(modifier: Modifier = Modifier, isAboveFoot: Boolean = false) {
    val messages = LocalBottomMessages.current
    val message = messages.current
    val rise = with(LocalDensity.current) { 16.dp.roundToPx() }
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier.then(if (isAboveFoot) Modifier else Modifier.navigationBarsPadding()).padding(horizontal = PageSides, vertical = 12.dp),
        enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { rise },
        exit = fadeOut(tween(160)),
    ) {
        // Keeps the words while it fades out.
        val shown = remember { LastShown() }.also { if (message != null) it.message = message }.message
        if (shown != null) MessageBox(shown, onAction = {
            messages.hide()
            shown.onAction()
        })
    }
}

private class LastShown(var message: BottomMessage? = null)

@Composable
private fun MessageBox(message: BottomMessage, onAction: () -> Unit) {
    val colors = Lottery.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.text, Lottery.shapes.button)
            .heightIn(min = 56.dp)
            .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(message.text, Modifier.weight(1f), color = colors.page, style = MaterialTheme.typography.titleMedium)
        if (message.action != null) {
            Box(
                Modifier.clip(Lottery.shapes.field).clickable(role = Role.Button, onClick = onAction).heightIn(min = 48.dp).padding(horizontal = 12.dp),
                Alignment.Center,
            ) {
                Text(
                    message.action,
                    color = colors.page,
                    style = MaterialTheme.typography.labelLarge,
                    textDecoration = TextDecoration.Underline,
                )
            }
        }
    }
}
