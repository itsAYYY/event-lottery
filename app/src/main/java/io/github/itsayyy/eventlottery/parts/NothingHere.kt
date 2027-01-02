package io.github.itsayyy.eventlottery.parts

import android.animation.ValueAnimator
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.theme.Lottery

/**
 * Two face-down cards with a few words under them, for a page that has nothing to show: still loading, broken,
 * offline or empty. It looks the same everywhere. The cards lift and fall while something [isBusy]. Where there's less
 * room, [cardWidth] makes them smaller, and null leaves them out.
 */
@Composable
fun NothingHere(
    title: String,
    details: String? = null,
    button: String? = null,
    onButton: () -> Unit = {},
    isBusy: Boolean = false,
    cardWidth: Dp? = CARD,
) {
    val moves = isBusy && remember { ValueAnimator.areAnimatorsEnabled() }
    Column(
        Modifier.fillMaxWidth().padding(top = 28.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (cardWidth != null) {
            Box((if (moves) Modifier.liftedWhileBusy() else Modifier).padding(bottom = 26.dp)) {
                CardBack(cardWidth, Modifier.graphicsLayer { rotationZ = -7f })
                CardBack(cardWidth, Modifier.graphicsLayer { rotationZ = 5f })
            }
        }
        Text(
            title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
        )
        if (details != null) {
            Text(
                details,
                Modifier.padding(top = 8.dp).widthIn(max = 280.dp),
                color = Lottery.colors.quietText,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        if (button != null) PageButton(button, ButtonLook.Blue, onButton, Modifier.padding(top = 22.dp).widthIn(min = 200.dp))
    }
}

/** For something that's still on its way, or that can't get here. [what] is like "your profile" or "the list". */
@Composable
fun NotHereYet(live: Live<*>, what: String, onTryAgain: () -> Unit) {
    val again = stringResource(R.string.button_try_again)
    when {
        live !is Live.Failed -> NothingHere(stringResource(R.string.getting, what), isBusy = true)
        live.why == Problem.NoConnection ->
            NothingHere(stringResource(R.string.offline_title), stringResource(R.string.offline_details, what), again, onTryAgain)
        else -> NothingHere(
            stringResource(R.string.wont_load, what.replaceFirstChar(Char::uppercase)),
            stringResource(R.string.wont_load_details),
            again,
            onTryAgain,
        )
    }
}

private val CARD = 127.dp

@Composable
private fun Modifier.liftedWhileBusy(): Modifier {
    val lift by rememberInfiniteTransition(label = "busy").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750, easing = EaseInOut), RepeatMode.Reverse),
        label = "lift",
    )
    return graphicsLayer {
        translationY = -7.dp.toPx() * lift
        rotationZ = -1.2f * lift
    }
}
