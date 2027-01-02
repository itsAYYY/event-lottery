package io.github.itsayyy.eventlottery.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.theme.Lottery

/**
 * The app's four sections. [share] is how much of the bar's width each one gets, and [shareWithCount] is that
 * while there's a number next to Alerts.
 */
enum class Tab(internal val route: Any, @StringRes internal val label: Int, internal val share: Float, internal val shareWithCount: Float) {
    WhatsOn(io.github.itsayyy.eventlottery.navigation.WhatsOn, R.string.tab_whats_on, share = 1.25f, shareWithCount = 1.25f),
    Mine(io.github.itsayyy.eventlottery.navigation.Mine, R.string.tab_mine, share = 1f, shareWithCount = 0.72f),
    Alerts(io.github.itsayyy.eventlottery.navigation.Alerts, R.string.tab_alerts, share = 1f, shareWithCount = 1.35f),
    Profile(MyProfile, R.string.tab_profile, share = 1f, shareWithCount = 0.88f),
}

private object BarLook {
    val padding = 6.dp
    val tabHeight = 52.dp
    val sideMargin = 20.dp
    val bottomMargin = 22.dp
    val widest = 480.dp
    val beforeCount = 6.dp
    val insideCount = 6.dp
    const val MOST_GROWTH = 1.2f
    const val MOST_COUNTED = 9
}

/** Leave this much room at the end of a scrolling screen, so the bar never covers the last row. */
val FloatingBarSpace = 110.dp

/** [waiting] is how many alerts need an answer. The bar shows it next to Alerts. */
@Composable
fun FloatingBar(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier, waiting: Int = 0) {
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
            Row(
                Modifier
                    .weight(if (waiting > 0) tab.shareWithCount else tab.share)
                    .clip(Lottery.shapes.openTab)
                    .background(if (open) colors.blueButton else Color.Transparent)
                    .selectable(selected = open, role = Role.Tab, onClick = { onSelect(tab) })
                    .heightIn(min = BarLook.tabHeight),
                horizontalArrangement = Arrangement.spacedBy(BarLook.beforeCount, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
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
                    if (tab == Tab.Alerts && waiting > 0) Count(waiting)
                }
            }
        }
    }
}

@Composable
private fun Count(waiting: Int) {
    val description = pluralStringResource(R.plurals.tab_alerts_waiting, waiting, waiting)
    Text(
        if (waiting > BarLook.MOST_COUNTED) "${BarLook.MOST_COUNTED}+" else waiting.toString(),
        Modifier
            .background(Lottery.colors.burgundyButton, CircleShape)
            .padding(horizontal = BarLook.insideCount)
            .semantics { contentDescription = description },
        color = Lottery.colors.onBurgundyButton,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
    )
}
