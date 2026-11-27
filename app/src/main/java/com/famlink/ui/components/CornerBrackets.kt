package com.famlink.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Four rounded "viewfinder" corner brackets, like the QR card and scanner in the mockup. */
fun Modifier.cornerBrackets(color: Color, length: Dp = 28.dp, radius: Dp = 22.dp, stroke: Dp = 3.dp): Modifier =
    drawWithContent {
        drawContent()
        val l = length.toPx()
        val r = radius.toPx().coerceAtMost(l)
        val k = 0.5523f // cubic Bézier constant for a quarter circle
        val i = stroke.toPx() / 2
        val corners = listOf(
            Offset(i, i) to Offset(1f, 1f),
            Offset(size.width - i, i) to Offset(-1f, 1f),
            Offset(i, size.height - i) to Offset(1f, -1f),
            Offset(size.width - i, size.height - i) to Offset(-1f, -1f),
        )
        for ((c, s) in corners) {
            val p = Path().apply {
                moveTo(c.x, c.y + s.y * l)
                lineTo(c.x, c.y + s.y * r)
                cubicTo(c.x, c.y + s.y * r * (1 - k), c.x + s.x * r * (1 - k), c.y, c.x + s.x * r, c.y)
                lineTo(c.x + s.x * l, c.y)
            }
            drawPath(p, color, style = Stroke(width = stroke.toPx(), cap = StrokeCap.Round))
        }
    }
