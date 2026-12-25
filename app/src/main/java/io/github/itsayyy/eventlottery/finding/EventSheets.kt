package io.github.itsayyy.eventlottery.finding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.theme.Lottery

/** Something that has to be sorted out before someone can join. */
enum class Question {
    /** Says why before the phone asks, because after two noes the phone stops asking. */
    ShareLocation,
    LocationRefused,
    CannotFindPhone,
    NeedsAccount,
    ConfirmEmail,
    NeedsProfile,
}

class QuestionTaps(
    val onShareLocation: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onFindAgain: () -> Unit,
    val onAccount: () -> Unit,
    val onSendAgain: () -> Unit,
    val onProfile: () -> Unit,
    val onClose: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionSheet(question: Question, organizer: String, email: String, taps: QuestionTaps) {
    ModalBottomSheet(
        onDismissRequest = taps.onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = Lottery.shapes.sheet,
        containerColor = Lottery.colors.raised,
        contentColor = Lottery.colors.text,
        scrimColor = Color(0x8C140C08),
        dragHandle = null,
    ) {
        QuestionContent(question, organizer, email, taps)
    }
}

@Composable
internal fun QuestionContent(question: Question, organizer: String, email: String, taps: QuestionTaps) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp)) {
        when (question) {
            Question.ShareLocation -> {
                MapDrawing()
                Words(R.string.where_title, stringResource(R.string.where_details, organizer))
                Choices(R.string.where_yes, taps.onShareLocation, R.string.button_not_now, taps.onClose)
            }
            Question.LocationRefused -> {
                Words(R.string.where_refused_title, stringResource(R.string.where_refused_details, organizer))
                Choices(R.string.where_settings, taps.onOpenSettings, R.string.button_not_now, taps.onClose)
            }
            Question.CannotFindPhone -> {
                Words(R.string.where_lost_title, stringResource(R.string.where_lost_details))
                Choices(R.string.button_try_again, taps.onFindAgain, R.string.button_not_now, taps.onClose)
            }
            Question.NeedsAccount -> {
                Words(R.string.account_title, stringResource(R.string.account_details, organizer))
                Choices(R.string.account_create, taps.onAccount, R.string.account_log_in, taps.onAccount)
                Box(Modifier.fillMaxWidth().clickable(onClick = taps.onClose).padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.button_not_now), style = MaterialTheme.typography.labelLarge)
                }
            }
            Question.ConfirmEmail -> {
                var isSent by rememberSaveable { mutableStateOf(false) }
                Words(R.string.confirm_title, stringResource(R.string.confirm_details, email))
                Choices(
                    yes = if (isSent) R.string.confirm_sent else R.string.confirm_again,
                    onYes = {
                        isSent = true
                        taps.onSendAgain()
                    },
                    no = R.string.button_not_now,
                    onNo = taps.onClose,
                    canSayYes = !isSent,
                )
            }
            Question.NeedsProfile -> {
                Words(R.string.profile_title, stringResource(R.string.profile_details))
                Choices(R.string.profile_yes, taps.onProfile, R.string.button_not_now, taps.onClose)
            }
        }
    }
}

@Composable
private fun Words(title: Int, details: String) {
    Text(
        stringResource(title),
        Modifier.padding(top = 16.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
    )
    Text(details, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Choices(yes: Int, onYes: () -> Unit, no: Int, onNo: () -> Unit, canSayYes: Boolean = true) {
    Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
        PageButton(stringResource(no), ButtonLook.BlueOutline, onNo, Modifier.weight(1f))
        PageButton(stringResource(yes), ButtonLook.Blue, onYes, Modifier.weight(1.5f), enabled = canSayYes)
    }
}

/** A few streets, a river, and a wide circle, to show that it's only roughly where someone is. */
@Composable
private fun MapDrawing() {
    val colors = Lottery.colors
    Canvas(Modifier.fillMaxWidth().aspectRatio(372f / 132f).clip(RoundedCornerShape(20.dp)).background(colors.page)) {
        scale(size.width / 372f, pivot = Offset.Zero) {
            drawPath(River, Color(0xFF5F78E6), alpha = 0.55f, style = Stroke(17f))
            drawPath(Streets, colors.line, style = Stroke(6f))
            drawCircle(colors.blueButton, radius = 44f, center = Offset(196f, 62f), alpha = 0.24f)
            drawCircle(colors.blueButton, radius = 44f, center = Offset(196f, 62f), style = Stroke(2.5f))
            drawPath(MapSpade, colors.blueText)
        }
    }
}

private fun pathOf(drawing: String): Path = PathParser().parsePathString(drawing).toPath()

private val River = pathOf("M-10 98C60 70 96 124 170 96S300 40 384 66")
private val Streets = pathOf("M-6 34H378M70 -6V138M150 -6L132 138M250 -6L268 138M330 -6V138M-6 74L378 118")
private val MapSpade = pathOf(
    "M196 45C197.8 50.4 210.4 56.7 210.4 65.2C210.4 69.8 207 72.5 203.4 72.5C200.6 72.5 198.4 71.1 197.1 68.8" +
        "C197.4 72.4 198.9 74.9 201.6 77H190.4C193.1 74.9 194.6 72.4 194.9 68.8C193.6 71.1 191.4 72.5 188.6 72.5" +
        "C185 72.5 181.6 69.8 181.6 65.2C181.6 56.7 194.2 50.4 196 45z",
)

/** The poster by itself, as big as the phone allows. A tap anywhere closes it, and so does Back. */
@Composable
internal fun WholePoster(eventName: String, poster: ImageBitmap, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xF0140C08)).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
            Image(poster, stringResource(R.string.poster_for, eventName), Modifier.fillMaxSize().padding(12.dp))
            LineIcon(
                stringResource(R.string.close),
                onClose,
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
                points = Cross,
            )
        }
    }
}
