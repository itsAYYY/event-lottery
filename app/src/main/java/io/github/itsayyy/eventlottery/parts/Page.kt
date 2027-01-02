package io.github.itsayyy.eventlottery.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.BackArrow
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.LineIcon
import io.github.itsayyy.eventlottery.finding.Table
import io.github.itsayyy.eventlottery.navigation.FloatingBarSpace
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlin.math.max

/** How far everything on a page stays from the sides of the screen. */
val PageSides = 20.dp

private val TITLE_BAR = 48.dp
private val ABOVE_TITLE = 4.dp

/** How much blue there is under the title. */
private val UNDER_TITLE = 34.dp

/** How far the [Page]'s hero sticks out under the blue. */
private val HERO_OVERLAP = 36.dp

/** How far the blue goes on under something that lies on it completely. */
private val BLUE_UNDER_IT = 20.dp

/**
 * The frame that most screens share: a blue top with a curved edge, the page under it, and maybe a [foot] with
 * the main button that never scrolls away.
 *
 * Without [onBack] it's one of the four main screens, so it leaves room for the floating bar. [hero] lies half on
 * the blue, like the card on someone's profile. [action] goes at the end of the title.
 */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
    hero: (@Composable () -> Unit)? = null,
    foot: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Frame(title, onBack, action, foot, isScrolled = { scroll.value > 0 }) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            PageTop(hero, sticksOut = HERO_OVERLAP)
            Column(Modifier.fillMaxWidth().padding(start = PageSides, end = PageSides, bottom = spaceAtTheEnd(onBack, foot)), content = content)
        }
    }
}

/**
 * The same frame for a list that can be long. Only the rows on the screen are drawn. [onBlue] lies on the blue under
 * the title, like the box to search in.
 */
@Composable
fun ListPage(
    title: String,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
    onBlue: (@Composable () -> Unit)? = null,
    foot: (@Composable () -> Unit)? = null,
    list: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    Frame(title, onBack, action, foot, isScrolled = { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 }) {
        LazyColumn(
            Modifier.fillMaxSize(),
            list,
            PaddingValues(start = PageSides, end = PageSides, bottom = spaceAtTheEnd(onBack, foot)),
        ) {
            item(key = "top") { Box(Modifier.fromSideToSide()) { PageTop(onBlue?.let { { InsideThePage(it) } }, sticksOut = -BLUE_UNDER_IT) } }
            content()
        }
    }
}

@Composable
private fun Frame(
    title: String,
    onBack: (() -> Unit)?,
    action: @Composable () -> Unit,
    foot: (@Composable () -> Unit)?,
    isScrolled: () -> Boolean,
    page: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Lottery.colors.page).imePadding()) {
        Box(Modifier.weight(1f)) {
            page()
            TitleBar(title, onBack, action, isScrolled)
            val overTheBar = if (onBack == null) Modifier.navigationBarsPadding().padding(bottom = 86.dp) else Modifier
            BottomMessageArea(overTheBar.align(Alignment.BottomCenter), isAboveFoot = foot != null)
        }
        if (foot != null) {
            Line()
            Box(
                Modifier.navigationBarsPadding().padding(start = PageSides, end = PageSides, top = 14.dp, bottom = 20.dp).fillMaxWidth(),
                propagateMinConstraints = true,
            ) { foot() }
        }
    }
}

/** Clear over the blue, and blue itself once the page scrolls under it. So the way back is always there. */
@Composable
private fun TitleBar(title: String, onBack: (() -> Unit)?, action: @Composable () -> Unit, isScrolled: () -> Boolean) {
    val blue = Lottery.colors.blueArea
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { if (isScrolled()) drawRect(blue) }
            .padding(top = statusBarHeight() + ABOVE_TITLE, start = if (onBack == null) PageSides else PageSides - 10.dp, end = PageSides)
            .height(TITLE_BAR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) LineIcon(stringResource(R.string.back), onBack, Modifier.padding(end = 6.dp), BackArrow)
        val type = MaterialTheme.typography
        val biggest = if (onBack == null) type.displaySmall else type.headlineMedium
        // Titles are big already, so they only grow a little with the phone's text size, and shrink when they don't fit.
        val growth = LocalDensity.current.fontScale.let { minOf(it, 1.25f) / it }
        BasicText(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = biggest.copy(color = Lottery.colors.onArea),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = biggest.fontSize * growth, stepSize = 0.5.sp),
        )
        action()
    }
}

/** The blue and the room for the title, which scroll away with the page. [sticksOut] is how far [hero] goes past the blue. */
@Composable
private fun PageTop(hero: (@Composable () -> Unit)?, sticksOut: Dp) {
    val title = statusBarHeight() + ABOVE_TITLE + TITLE_BAR
    if (hero == null) {
        Column {
            Table(height = title + UNDER_TITLE)
            Spacer(Modifier.height(16.dp))
        }
    } else {
        HeroOnTheBlue(title, sticksOut, hero)
    }
}

@Composable
private fun InsideThePage(content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().padding(horizontal = PageSides), propagateMinConstraints = true) { content() }

/** Puts the hero under the title, and makes the blue end [sticksOut] above the hero's own end. */
@Composable
private fun HeroOnTheBlue(title: Dp, sticksOut: Dp, hero: @Composable () -> Unit) {
    Layout({
        Table(height = title)
        hero()
    }) { (table, card), constraints ->
        val picture = card.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val end = title.roundToPx() + picture.height
        val blue = end - sticksOut.roundToPx()
        val top = table.measure(constraints.copy(minHeight = blue, maxHeight = blue))
        layout(constraints.maxWidth, max(end, blue) + 16.dp.roundToPx()) {
            top.place(0, 0)
            picture.place((constraints.maxWidth - picture.width) / 2, title.roundToPx())
        }
    }
}

@Composable
private fun statusBarHeight(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

@Composable
private fun spaceAtTheEnd(onBack: (() -> Unit)?, foot: (@Composable () -> Unit)?): Dp = when {
    onBack == null -> FloatingBarSpace + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    foot == null -> 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    else -> 24.dp
}

/** For something in a [ListPage] that has to reach both sides of the screen. */
private fun Modifier.fromSideToSide(): Modifier = layout { measurable, constraints ->
    val sides = PageSides.roundToPx()
    val placed = measurable.measure(constraints.offset(horizontal = 2 * sides))
    layout(constraints.maxWidth, placed.height) { placed.place(-sides, 0) }
}
