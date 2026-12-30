package io.github.itsayyy.eventlottery.organizing

import android.animation.ValueAnimator
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.finding.BackArrow
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.LineIcon
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Table
import io.github.itsayyy.eventlottery.theme.Lottery

// The parts that every page in this folder is made of.

internal val SIDES = 20.dp
internal val TOP_BAR = 48.dp

/** How far the blue table reaches on a page that has no card on it. */
internal val LOW_TABLE = TOP_BAR + 38.dp

@Composable
internal fun statusBarHeight(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

/** A page with a title on a low blue table, and something to do in its [foot]. The rest scrolls. */
@Composable
internal fun ScrollingPage(
    title: String,
    onBack: () -> Unit,
    foot: (@Composable () -> Unit)? = null,
    scroll: ScrollState = rememberScrollState(),
    tableHeight: Dp = LOW_TABLE,
    message: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val statusBar = statusBarHeight()
    PageFrame(title, onBack, isScrolled = scroll.value > 0, foot, message) {
        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Table(statusBar + tableHeight)
            Column(Modifier.fillMaxWidth().padding(top = statusBar + TOP_BAR, start = SIDES, end = SIDES, bottom = 28.dp), content = content)
        }
    }
}

/** What stays in place while a page scrolls: the title, the [foot], and a [message] just above that. */
@Composable
internal fun PageFrame(
    title: String,
    onBack: () -> Unit,
    isScrolled: Boolean,
    foot: (@Composable () -> Unit)? = null,
    message: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Lottery.colors.page).imePadding()) {
        Box(Modifier.weight(1f)) {
            content()
            TitleBar(title, isScrolled, onBack, style = MaterialTheme.typography.headlineMedium)
            Box(Modifier.align(Alignment.BottomCenter).padding(start = SIDES, end = SIDES, bottom = 16.dp)) { message() }
        }
        if (foot != null) FootArea { foot() } else Spacer(Modifier.navigationBarsPadding())
    }
}

/** Clear over the table, and blue once the page scrolls under it. */
@Composable
internal fun TitleBar(
    title: String,
    isScrolled: Boolean,
    onBack: () -> Unit,
    style: TextStyle = MaterialTheme.typography.titleLarge,
    ink: Color = Lottery.colors.onArea,
    end: @Composable () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (isScrolled) Lottery.colors.blueArea else Color.Transparent)
            .padding(top = statusBarHeight(), start = SIDES - 10.dp, end = SIDES)
            .height(TOP_BAR),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        LineIcon(stringResource(R.string.back), onBack, points = BackArrow, ink = ink)
        // The bar never grows. With large text the letters still fit, but not the empty space above and below them.
        Text(
            title,
            Modifier.weight(1f).wrapContentHeight(unbounded = true).semantics { heading() },
            color = ink,
            style = style,
        )
        end()
    }
}

/** Stays at the bottom while the page scrolls, above the keyboard. */
@Composable
internal fun FootArea(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().background(Lottery.colors.page)) {
        Line()
        Column(Modifier.navigationBarsPadding().padding(start = SIDES, end = SIDES, top = 16.dp, bottom = 20.dp)) { content() }
    }
}

/** Something people should know about the whole page, above the rest of it. */
@Composable
internal fun Notice(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier
            .fillMaxWidth()
            .background(Lottery.colors.raised, Lottery.shapes.button)
            .padding(16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.labelLarge,
    )
}

/**
 * For when there's nothing to show. The cards lie face down, like an event that's still loading, and they move
 * while the app [isWaiting] for something.
 */
@Composable
internal fun PileOfCards(
    title: String,
    details: String? = null,
    button: String? = null,
    onTap: () -> Unit = {},
    isWaiting: Boolean = false,
) {
    val moves = isWaiting && remember { ValueAnimator.areAnimatorsEnabled() }
    Column(
        Modifier.fillMaxWidth().padding(top = 32.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(if (moves) Modifier.lifting() else Modifier) {
            CardBack(128.dp, Modifier.graphicsLayer { rotationZ = -7f })
            CardBack(128.dp, Modifier.graphicsLayer { rotationZ = 5f })
        }
        Spacer(Modifier.height(28.dp))
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        details?.let {
            Text(
                it,
                Modifier.padding(top = 8.dp).widthIn(max = 300.dp),
                color = Lottery.colors.quietText,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        button?.let {
            Spacer(Modifier.height(22.dp))
            PageButton(it, ButtonLook.Blue, onTap, Modifier.widthIn(min = 200.dp))
        }
    }
}

/** Lifts the cards a little and puts them down again, for as long as it takes. */
@Composable
private fun Modifier.lifting(): Modifier {
    val lift by rememberInfiniteTransition(label = "waiting").animateFloat(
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

/** Comes up over the page to ask something. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuestionSheet(onClose: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = Lottery.shapes.sheet,
        containerColor = Lottery.colors.raised,
        contentColor = Lottery.colors.text,
        scrimColor = Color(0x8C140C08),
        dragHandle = null,
        content = { content() },
    )
}

/** What a [QuestionSheet] says, with a no and a yes under it. [under] is for a third way out. */
@Composable
internal fun QuestionWords(
    title: String,
    details: String,
    no: String,
    onNo: () -> Unit,
    yes: String,
    onYes: () -> Unit,
    under: @Composable () -> Unit = {},
) {
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = SIDES, end = SIDES, top = 28.dp, bottom = 20.dp),
    ) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        Text(details, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(20.dp))
        ButtonPair(other = { PageButton(no, ButtonLook.BlueOutline, onNo) }, main = { PageButton(yes, ButtonLook.Blue, onYes) })
        under()
    }
}
