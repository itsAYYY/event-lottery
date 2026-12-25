package io.github.itsayyy.eventlottery.organizing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.google.zxing.common.BitMatrix
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CORNER_RADIUS
import io.github.itsayyy.eventlottery.card.CardColors
import io.github.itsayyy.eventlottery.card.cardShadow
import io.github.itsayyy.eventlottery.theme.LightColors
import io.github.itsayyy.eventlottery.theme.Lottery

/** The back of a new event's card: its QR code, with the event's name under it. One card unit is [unit]. */
@Composable
internal fun CodeCard(eventName: String, code: BitMatrix, unit: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(unit * CORNER_RADIUS)
    val description = stringResource(R.string.code_for, eventName)
    Box(
        modifier
            .size(unit * CARD_WIDTH, unit * CARD_HEIGHT)
            .cardShadow(unit, shape, joined = false)
            .background(Lottery.colors.cardFace, shape),
    ) {
        Spacer(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = unit * CODE_TOP)
                .size(unit * CODE_SIZE)
                .semantics { contentDescription = description }
                .drawWithCache {
                    val squares = squaresPath(code, size)
                    onDrawBehind { drawPath(squares, CardColors.table) }
                },
        )
        val textSize = with(LocalDensity.current) { (unit * if (eventName.length > 16) 1.9f else 2.7f).toSp() }
        Text(
            eventName,
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = unit).padding(bottom = unit * 1.7f),
            color = PrintedInk,
            style = MaterialTheme.typography.headlineMedium,
            fontSize = textSize,
            lineHeight = textSize * 1.15f,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Every dark square as one shape, so there are no hairlines between them. */
private fun squaresPath(code: BitMatrix, size: Size): Path {
    val side = size.width / code.width
    return Path().apply {
        for (row in 0 until code.height) {
            for (column in 0 until code.width) {
                if (code[column, row]) addRect(Rect(Offset(column * side, row * side), Size(side, side)))
            }
        }
    }
}

/** In card units. It leaves the scanner's [QUIET_SQUARES] free on every side. */
private const val CODE_SIZE = 20.4f
private const val CODE_TOP = 3.2f

/** Cards are cream in dark mode too, so what's printed on them stays dark. */
private val PrintedInk = LightColors.text
