package io.github.itsayyy.eventlottery.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.theme.Lottery

/** The app's four sections. [share] is how much of the bar's width each one gets. */
enum class Tab(internal val route: Any, @StringRes internal val label: Int, internal val share: Float = 1f) {
    WhatsOn(io.github.itsayyy.eventlottery.navigation.WhatsOn, R.string.tab_whats_on, share = 1.25f),
    Mine(io.github.itsayyy.eventlottery.navigation.Mine, R.string.tab_mine),
    Alerts(io.github.itsayyy.eventlottery.navigation.Alerts, R.string.tab_alerts),
    Profile(MyProfile, R.string.tab_profile),
}

private object BarLook {
    val padding = 6.dp
    val tabHeight = 52.dp
    val sideMargin = 20.dp
    val bottomMargin = 22.dp
    val widest = 480.dp
    const val MOST_GROWTH = 1.2f
}

/** Leave this much room at the end of a scrolling screen, so the bar never covers the last row. */
val FloatingBarSpace = 110.dp

@Composable
fun FloatingBar(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val colors = Lottery.colors
    val density = LocalDensity.current
    // The bar can't get wider, so its words stop growing before they no longer fit.
    val barDensity = Density(density.density, minOf(density.fontScale, BarLook.MOST_GROWTH))
    Row(
        modifier
            // Stays above the phone's own bar when that is taller than the usual gap.
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = BarLook.bottomMargin)))
            .padding(horizontal = BarLook.sideMargin)
            .widthIn(max = BarLook.widest)
            .fillMaxWidth()
            .dropShadow(Lottery.shapes.bar, Shadow(2.dp, Color(0x333C280A), offset = DpOffset(0.dp, 1.dp)))
            .dropShadow(Lottery.shapes.bar, Shadow(30.dp, Color(0x4D3C280A), offset = DpOffset(0.dp, 12.dp)))
            .background(colors.raised, Lottery.shapes.bar)
            .padding(BarLook.padding)
            .selectableGroup(),
    ) {
        Tab.entries.forEach { tab ->
            val open = tab == selected
            Box(
                Modifier
                    .weight(tab.share)
                    .clip(Lottery.shapes.openTab)
                    .background(if (open) colors.blueButton else Color.Transparent)
                    .selectable(selected = open, role = Role.Tab, onClick = { onSelect(tab) })
                    .heightIn(min = BarLook.tabHeight),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalDensity provides barDensity) {
                    Text(
                        stringResource(tab.label),
                        color = if (open) colors.onBlueButton else colors.text,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (open) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
