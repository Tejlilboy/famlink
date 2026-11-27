package com.famlink.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Stroke-style icons (24x24 grid, round caps), drawn from the same SVG paths as the mockup.
 * Tint them with Icon(tint = ...).
 */
object FamIcons {
    private fun icon(name: String, vararg paths: String, stroke: Float = 1.8f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = null,
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = stroke,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float) =
        "M${x + rx} ${y}h${w - 2 * rx}a$rx $rx 0 0 1 $rx ${rx}v${h - 2 * rx}a$rx $rx 0 0 1 ${-rx} ${rx}" +
            "h${-(w - 2 * rx)}a$rx $rx 0 0 1 ${-rx} ${-rx}v${-(h - 2 * rx)}a$rx $rx 0 0 1 $rx ${-rx}z"

    private const val SHIELD = "M12 3l8 3v6c0 4.5-3.4 8.2-8 9-4.6-.8-8-4.5-8-9V6z"

    val Scan = icon("scan", "M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3M7 12h10")
    val Settings = icon(
        "settings", circle(12f, 12f, 3f),
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
    )
    val Lock = icon("lock", rect(5f, 11f, 14f, 10f, 2f), "M8 11V7a4 4 0 0 1 8 0v4", stroke = 2.2f)
    val Shield = icon("shield", SHIELD)
    val ShieldCheck = icon("shieldCheck", SHIELD, "M9 12l2 2 4-4")
    val Family = icon("family", circle(9f, 8f, 3.5f), "M2.5 20a6.5 6.5 0 0 1 13 0", circle(17f, 9f, 2.5f), "M16 14.2a5 5 0 0 1 5.5 5.8")
    val Chat = icon("chat", "M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.6A8 8 0 1 1 21 12z")
    val Plus = icon("plus", "M12 5v14M5 12h14", stroke = 2f)
    val Back = icon("back", "M15 5l-7 7 7 7", stroke = 2f)
    val Close = icon("close", "M6 6l12 12M18 6L6 18", stroke = 2f)
    val SendUp = icon("send", "M12 19V5M6 11l6-6 6 6", stroke = 2.2f)
    val Photo = icon("photo", rect(3f, 4f, 18f, 16f, 3f), circle(9f, 10f, 2f), "M21 16l-5-5-9 9")
    val Copy = icon("copy", rect(9f, 9f, 11f, 11f, 2f), "M5 15H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v1")
    val Check = icon("check", "M5 12l5 5 9-10", stroke = 2.2f)
    val Hash = icon("hash", "M4 9h16M4 15h16M10 3L8 21M16 3l-2 18")
    val Trash = icon("trash", "M4 7h16M10 11v6M14 11v6M6 7l1 13a1 1 0 0 0 1 1h8a1 1 0 0 0 1-1l1-13M9 7V4h6v3")
    val Retry = icon("retry", "M20 11a8 8 0 1 0-2.3 5.7M20 4v7h-7")
    val Edit = icon("edit", "M4 20h4L19 9l-4-4L4 16v4zM13.5 6.5l4 4")
    val Key = icon("key", circle(8f, 15f, 4f), "M10.8 12.2L20 3M16 7l3 3M14 9l2 2")

    val Mic = icon("mic", rect(9f, 2f, 6f, 12f, 3f), "M19 10v1a7 7 0 0 1-14 0v-1M12 18v4M8 22h8")
    val Play = icon("play", "M7 4.5v15l12-7.5z", stroke = 2f)
    val Pause = icon("pause", "M8 5v14M16 5v14", stroke = 2.6f)
    val MapPin = icon("mapPin", "M20 10c0 6.5-8 12-8 12s-8-5.5-8-12a8 8 0 0 1 16 0z", circle(12f, 10f, 3f))
    val ThumbUp = icon("thumbUp", "M7 10v11M7 10l4-8a3 3 0 0 1 3 3v4h5.5a2 2 0 0 1 2 2.3l-1.3 8a2 2 0 0 1-2 1.7H7M7 10H4a1 1 0 0 0-1 1v9a1 1 0 0 0 1 1h3")
    val External = icon("external", "M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5")

    /** Reaction id -> icon (stroke style, per the design: no emoji). */
    fun reactionIcon(id: String?): ImageVector? = when (id) {
        "heart" -> Heart; "like" -> ThumbUp; "haha" -> Smile; "star" -> Star; "ok" -> Check
        else -> null
    }

    // Avatar icons for the kid-friendly picker.
    val Star = icon("star", "M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z")
    val Heart = icon("heart", "M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z")
    val Sun = icon("sun", circle(12f, 12f, 4f), "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")
    val Moon = icon("moon", "M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z")
    val Music = icon("music", "M9 18V5l12-2v13", circle(6f, 18f, 3f), circle(18f, 16f, 3f))
    val Zap = icon("zap", "M13 2L3 14h9l-1 8 10-12h-9l1-8z")
    val Smile = icon("smile", circle(12f, 12f, 10f), "M8 14s1.5 2 4 2 4-2 4-2", "M9 9h.01M15 9h.01", stroke = 2f)
    val Cloud = icon("cloud", "M18 10h-1.26A8 8 0 1 0 9 20h9a5 5 0 0 0 0-10z")

    fun avatarIcon(id: String): ImageVector? = when (id) {
        "star" -> Star; "heart" -> Heart; "sun" -> Sun; "moon" -> Moon
        "music" -> Music; "zap" -> Zap; "smile" -> Smile; "cloud" -> Cloud
        else -> null
    }
}
