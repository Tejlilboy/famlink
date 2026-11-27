package com.famlink.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.famlink.ui.theme.Fam

/*
 * Slim, translucent vertical scrollbar that fades in only while scrolling.
 * No track, no permanent bar, never horizontal (per the design spec).
 */

private fun DrawScope.drawThumb(fraction: Float, visibleRatio: Float, alpha: Float) {
    if (alpha <= 0f || visibleRatio >= 1f) return
    val w = 3.dp.toPx()
    val inset = 3.dp.toPx()
    val thumbH = (size.height * visibleRatio).coerceAtLeast(28.dp.toPx())
    val y = fraction.coerceIn(0f, 1f) * (size.height - thumbH)
    drawRoundRect(
        color = Fam.Scrollbar,
        topLeft = Offset(size.width - w - inset, y),
        size = Size(w, thumbH),
        cornerRadius = CornerRadius(w / 2),
        alpha = alpha,
    )
}

fun Modifier.fadingScrollbar(state: LazyListState, reverse: Boolean = false): Modifier = composed {
    val alpha by animateFloatAsState(
        targetValue = if (state.isScrollInProgress) 1f else 0f,
        animationSpec = tween(if (state.isScrollInProgress) 120 else 700),
        label = "scrollbar",
    )
    drawWithContent {
        drawContent()
        val info = state.layoutInfo
        val visible = info.visibleItemsInfo
        if (visible.isEmpty() || info.totalItemsCount == 0) return@drawWithContent
        // Estimate total content height from the average item size on screen.
        val avg = visible.sumOf { it.size }.toFloat() / visible.size
        val content = avg * info.totalItemsCount
        val viewport = size.height
        if (content <= viewport) return@drawWithContent
        val scrolled = state.firstVisibleItemIndex * avg + state.firstVisibleItemScrollOffset
        var fraction = scrolled / (content - viewport)
        if (reverse) fraction = 1f - fraction
        drawThumb(fraction, viewport / content, alpha)
    }
}

fun Modifier.fadingScrollbar(state: ScrollState): Modifier = composed {
    val alpha by animateFloatAsState(
        targetValue = if (state.isScrollInProgress) 1f else 0f,
        animationSpec = tween(if (state.isScrollInProgress) 120 else 700),
        label = "scrollbar",
    )
    drawWithContent {
        drawContent()
        if (state.maxValue == 0 || state.maxValue == Int.MAX_VALUE) return@drawWithContent
        val viewport = size.height
        val content = viewport + state.maxValue
        drawThumb(state.value.toFloat() / state.maxValue, viewport / content, alpha)
    }
}
