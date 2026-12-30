package io.github.itsayyy.eventlottery.alerts

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.graphics.toColorInt
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.grey
import io.github.itsayyy.eventlottery.finding.timeText
import kotlin.math.PI
import kotlin.math.cos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val WIDTH = 66.dp

/**
 * The little card in front of an alert. It lies face down while a result is waiting. When someone says yes, it
 * spins into its new look, so a yes feels like joining anywhere else.
 */
@Composable
internal fun AlertCard(row: AlertRow, posterOf: (eventId: String) -> Flow<Live<Poster?>>) {
    var shown by remember { mutableStateOf(row) }
    val spin = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(row) {
        val saidYes = shown.news.isQuestionToJoin && row.news.isYes && ValueAnimator.areAnimatorsEnabled()
        if (saidYes) {
            spin.snapTo(0f)
            spin.animateTo(0.5f, spinning)
            shown = row
            spin.animateTo(1f, spinning)
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        shown = row
        spin.snapTo(0f)
    }

    val event = shown.event
    // The row next to it says everything the card does.
    Box(Modifier.size(WIDTH, WIDTH / CARD_WIDTH * CARD_HEIGHT).clearAndSetSemantics {}) {
        val pose = Modifier.graphicsLayer {
            val lift = if (spin.value < 0.5f) Rising.transform(spin.value * 2) else 1 - Falling.transform(spin.value * 2 - 1)
            rotationY = 360 * spin.value
            translationY = -12.dp.toPx() * lift
            scaleX = lerp(1f, 1.25f, lift)
            scaleY = scaleX
            cameraDistance = 4f
        }
        val showsBack = event == null || shown.news is News.ResultReady || cos(spin.value * 2 * PI) < 0
        if (showsBack) {
            CardBack(WIDTH, pose)
        } else {
            val picture = rememberPicture(event, posterOf) ?: return@Box
            val face = CardFace(event.name, event.spots, picture, shown.foil)
            EventCard(face, WIDTH, if (shown.news is News.EventRemoved) pose.grey() else pose)
        }
    }
}

private val News.isQuestionToJoin get() = this is News.Invited || this is News.AskedToHelp || this is News.AskedToTakeOver
private val News.isYes get() = this == News.InDraw || this == News.NowCoOrganizer || this == News.NowOwner

/** Half of the spin. Both halves together take 420. */
private val spinning = tween<Float>(210, easing = LinearEasing)
private val Rising = EaseOut
private val Falling = CubicBezierEasing(0.6f, 0f, 0.9f, 0.5f)

/** The event's own drawing, or its poster once that's unpacked. Null until then. */
@Composable
private fun rememberPicture(event: Event, posterOf: (String) -> Flow<Live<Poster?>>): CardPicture? {
    val drawn = CardPicture.Spade(event.dayText(), event.timeText(), SpadePosition.forEvent(event.id))
    if (!event.hasPoster) return drawn
    val poster by produceState<LoadedPoster?>(null, event.id) {
        posterOf(event.id)
            .filter { it != Live.Loading }
            .map { (it as? Live.Here)?.value }
            .collect { saved -> value = LoadedPoster(saved?.let { withContext(Dispatchers.Default) { it.asPicture() } }) }
    }
    // A picture that can't be loaded or read is no reason to leave the card empty.
    return poster?.let { it.picture ?: drawn }
}

private class LoadedPoster(val picture: CardPicture.Poster?)

private fun Poster.asPicture(): CardPicture.Poster? {
    val bytes = image.toBytes()
    val picture: ImageBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() ?: return null
    return CardPicture.Poster(picture, PosterPlacement(zoom, x, y), Color(background.toColorInt()), corners)
}
