package io.github.itsayyy.eventlottery.finding

import android.animation.ValueAnimator
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.organizing.InviteScan
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant

enum class CameraAccess {
    /** The page explains what it's for before the phone asks. */
    NotAsked,
    Refused,
    Open,

    /** Another app has it, or the phone has none. */
    WillNotOpen,
}

class ScanTaps(
    val onBack: () -> Unit,
    /** Makes the phone ask whether the app can use the camera. */
    val onAllow: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onSearch: () -> Unit,
    val onScanAgain: () -> Unit,
    val onOpen: (eventId: String) -> Unit,
)

/** A window for the camera, with what's going on under it. [picture] is what the camera sees. */
@Composable
fun ScanPage(camera: CameraAccess, scanning: Scanning, now: Instant, taps: ScanTaps, picture: @Composable (Modifier) -> Unit) =
    Page(stringResource(R.string.whats_on_scan), taps.onBack) {
        when (camera) {
            CameraAccess.NotAsked ->
                NothingHere(stringResource(R.string.scan_ask), stringResource(R.string.scan_ask_details), stringResource(R.string.scan_go_on), taps.onAllow)
            CameraAccess.Refused -> {
                NothingHere(
                    stringResource(R.string.scan_refused),
                    stringResource(R.string.scan_refused_details),
                    stringResource(R.string.where_settings),
                    taps.onOpenSettings,
                )
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp)) { PageLink(stringResource(R.string.scan_search), taps.onSearch) }
            }
            CameraAccess.Open, CameraAccess.WillNotOpen -> {
                val words = if (camera == CameraAccess.WillNotOpen) wontOpen else scanning.words
                CameraWindow(scanning, now, isOff = words.button != null, taps.onOpen, picture)
                Words(words, onButton = if (camera == CameraAccess.WillNotOpen) taps.onSearch else taps.onScanAgain)
            }
        }
    }

/** With a [button], the camera has stopped until someone taps it. */
private data class ScanWords(@StringRes val title: Int, @StringRes val details: Int?, @StringRes val button: Int? = null)

private val wontOpen = ScanWords(R.string.scan_wont_open, R.string.scan_wont_open_details, R.string.scan_search)

private val Scanning.words: ScanWords
    get() = when (this) {
        Scanning.Looking -> ScanWords(R.string.scan_look, R.string.scan_look_details)
        Scanning.NotOurs -> ScanWords(R.string.scan_other, R.string.scan_other_details)
        Scanning.Checking -> ScanWords(R.string.scan_checking, R.string.scan_checking_details)
        is Scanning.Found, is Scanning.Ready -> ScanWords(R.string.scan_found, null)
        is Scanning.CouldNotInvite -> when (why) {
            InviteScan.NoLongerWorks -> ScanWords(R.string.scan_ran_out, R.string.scan_ran_out_details, R.string.scan_again)
            InviteScan.NoConnection -> ScanWords(R.string.whats_on_offline, R.string.scan_offline_details, R.string.button_try_again)
            InviteScan.SomethingElse, InviteScan.Invited, InviteScan.CanAlreadySee ->
                ScanWords(R.string.scan_failed, R.string.scan_failed_details, R.string.scan_again)
        }
    }

@Composable
private fun CameraWindow(scanning: Scanning, now: Instant, isOff: Boolean, onOpen: (String) -> Unit, picture: @Composable (Modifier) -> Unit) {
    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val isFound = scanning is Scanning.Found || scanning is Scanning.Ready
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(isFound) { if (isFound) haptics.performHapticFeedback(HapticFeedbackType.Confirm) }
    val marks by animateFloatAsState(if (isFound) 0.9f else 1f, tween(220, easing = Settling), label = "marks")
    val dimmed by animateFloatAsState(if (isOff) 0.6f else 0f, tween(160), label = "dimmed")
    // Half of the screen leaves room for the words under it, also on a small phone. A button needs more.
    val share by animateFloatAsState(if (isOff) 0.4f else 0.5f, tween(220, easing = Settling), label = "share")
    val label = stringResource(R.string.scan_camera)
    Box(
        Modifier
            .fillMaxWidth()
            .height((screen * share).coerceAtLeast(MARKS + 40.dp))
            .clip(Lottery.shapes.bar)
            .background(Dark)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) {
        picture(Modifier.fillMaxSize())
        Spacer(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = dimmed) })
        Spacer(
            Modifier
                .size(MARKS)
                .graphicsLayer {
                    scaleX = marks
                    scaleY = marks
                }
                .cornerMarks(Lottery.colors.onArea, strength = { 1 - dimmed }),
        )
        if (scanning is Scanning.Ready) TheirCard(scanning, now, onOpen)
    }
}

/** The event's card, turning over between the marks before its page opens. */
@Composable
private fun TheirCard(ready: Scanning.Ready, now: Instant, onOpen: (String) -> Unit) {
    val turn = remember { Animatable(-90f) }
    LaunchedEffect(Unit) {
        if (ready.card != null && ValueAnimator.areAnimatorsEnabled()) turn.animateTo(0f, tween(260, easing = Settling)) else turn.snapTo(0f)
        onOpen(ready.eventId)
    }
    val card = ready.card ?: return
    val face = card.poster?.let { CardFace(card.listed.event.name, card.listed.event.spots, it, card.listed.foil) }
        ?: faceWithoutPoster(card.listed.event, card.listed.foil)
    EventCard(
        face,
        MARKS * 0.9f / CARD_HEIGHT * CARD_WIDTH,
        Modifier.openable(card.listed.details(now), face).graphicsLayer {
            rotationY = turn.value
            cameraDistance = farAway()
        },
    )
}

@Composable
private fun Words(words: ScanWords, onButton: () -> Unit) {
    val type = MaterialTheme.typography
    Column(
        Modifier.fillMaxWidth().padding(top = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(words.title), Modifier.semantics { heading() }, style = type.headlineMedium, textAlign = TextAlign.Center)
        if (words.details != null) {
            Text(
                stringResource(words.details),
                Modifier.padding(top = 6.dp).widthIn(max = 320.dp),
                color = Lottery.colors.quietText,
                style = type.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        if (words.button != null) {
            PageButton(stringResource(words.button), ButtonLook.Blue, onButton, Modifier.padding(top = 16.dp).widthIn(min = 200.dp))
        }
    }
}

/** Four rounded corners, to show where the code should go. */
private fun Modifier.cornerMarks(color: Color, strength: () -> Float) = drawBehind {
    val round = 26.dp.toPx()
    val arm = 44.dp.toPx()
    val corner = Path().apply {
        moveTo(0f, arm)
        lineTo(0f, round)
        arcTo(Rect(Offset.Zero, radius = round).translate(round, round), 180f, 90f, forceMoveTo = false)
        lineTo(arm, 0f)
    }
    val line = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
    repeat(4) { turns -> rotate(90f * turns) { drawPath(corner, color, strength(), line) } }
}

private val MARKS = 200.dp

/** What's in the window before the camera is on. It's the same in dark mode, like a camera's own picture. */
private val Dark = Color(0xFF3A332C)
