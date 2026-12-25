package io.github.itsayyy.eventlottery.organizing

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.eventLink

/**
 * The squares of an event's QR code, without the empty border that a scanner needs around it. Leave
 * [QUIET_SQUARES] free on every side.
 *
 * Null for a private event. A code is for putting up where anyone can scan it.
 */
fun Event.codeSquares(): BitMatrix? = if (inviteOnly) null else QRCodeWriter().encode(
    eventLink(id),
    BarcodeFormat.QR_CODE,
    // The smallest it can be: one point for each square.
    0,
    0,
    mapOf(
        EncodeHintType.MARGIN to 0,
        // Still scans with about a quarter of it covered, like a creased poster or a thumb on the edge.
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.Q,
    ),
)

const val QUIET_SQUARES = 4
