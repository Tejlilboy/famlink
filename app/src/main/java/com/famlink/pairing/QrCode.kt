package com.famlink.pairing

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Draws a QR code with ZXing's encoder; each module is drawn as a crisp square. Works offline. */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier, dark: Color, light: Color) {
    val matrix: BitMatrix = remember(text) {
        QRCodeWriter().encode(
            text, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
        )
    }
    Canvas(modifier) {
        drawRect(light)
        val n = matrix.width
        val cell = size.minDimension / n
        // Overlap by a hair so no seams appear between modules.
        val s = Size(cell + 0.5f, cell + 0.5f)
        for (y in 0 until n) for (x in 0 until n) {
            if (matrix.get(x, y)) drawRect(dark, Offset(x * cell, y * cell), s)
        }
    }
}
