package com.famlink.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.famlink.data.Avatar
import com.famlink.ui.theme.Fam
import com.famlink.ui.theme.FamType

// ---------------- Backgrounds ----------------

/** The subtle square grid behind main screens. */
fun Modifier.gridBackground(spacing: Dp = 32.dp, color: Color = Fam.Grid): Modifier = drawBehind {
    val step = spacing.toPx()
    val line = 1.dp.toPx()
    var x = 0f
    while (x < size.width) { drawRect(color, Offset(x, 0f), androidx.compose.ui.geometry.Size(line, size.height)); x += step }
    var y = 0f
    while (y < size.height) { drawRect(color, Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, line)); y += step }
}

/** The dot texture behind conversations. */
fun Modifier.dotBackground(spacing: Dp = 20.dp, color: Color = Fam.Dots): Modifier = drawBehind {
    val step = spacing.toPx()
    val r = 1.dp.toPx() / 2f + 0.5f
    var y = step / 2
    while (y < size.height) {
        var x = step / 2
        while (x < size.width) { drawCircle(color, r, Offset(x, y)); x += step }
        y += step
    }
}

/** Dashed rounded outline (used for the "only family can reach you" note). */
fun Modifier.dashedBorder(color: Color = Fam.Dashed, radius: Dp = 20.dp): Modifier = drawBehind {
    val w = 1.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(w / 2, w / 2),
        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}

// ---------------- Avatar ----------------

@Composable
fun FamAvatar(
    name: String,
    avatar: Avatar,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
) {
    val p = Fam.palette(avatar.color)
    val corner = size * 0.35f
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(p.fill)
            .border(1.5.dp, p.ring, RoundedCornerShape(corner)),
        contentAlignment = Alignment.Center,
    ) {
        val icon = FamIcons.avatarIcon(avatar.icon)
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = p.text, modifier = Modifier.size(size * 0.48f))
        } else {
            Text(
                Avatar.initials(name),
                style = FamType.Heading.copy(fontSize = (size.value * 0.38f).sp, color = p.text),
            )
        }
    }
}

/** Small dot on the avatar corner; used for "verified" in Phase 1 (no presence tracking yet). */
@Composable
fun StatusDot(color: Color, ringColor: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .offset(3.dp, 3.dp)
            .size(14.dp)
            .clip(CircleShape)
            .background(ringColor)
            .padding(3.dp)
            .clip(CircleShape)
            .background(color)
    )
}

// ---------------- Badges & labels ----------------

@Composable
fun SecureBadge(text: String, modifier: Modifier = Modifier, icon: ImageVector = FamIcons.Lock, small: Boolean = false) {
    Row(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Fam.SecureBg)
            .border(1.dp, Fam.SecureBorder, RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (small) 6.dp else 8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Fam.SecureText, modifier = Modifier.size(if (small) 11.dp else 12.dp))
        Text(text, style = FamType.Mono.copy(color = Fam.SecureText, fontSize = if (small) 10.sp else 11.sp))
    }
}

@Composable
fun MonoText(text: String, modifier: Modifier = Modifier, color: Color = Fam.TextMuted, style: TextStyle = FamType.Mono) {
    Text(text, modifier = modifier, style = style.copy(color = color), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun FamilyOnlyNote(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .dashedBorder()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(FamIcons.Shield, contentDescription = null, tint = Fam.TextMuted, modifier = Modifier.size(20.dp))
        Text(text, style = FamType.Small)
    }
}

// ---------------- Buttons ----------------

/** 44dp square outlined icon button (header actions). */
@Composable
fun IconSquareButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Fam.Text,
    outlined: Boolean = true,
    size: Dp = 44.dp,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .then(if (outlined) Modifier.background(Fam.Surface).border(1.dp, Fam.Border, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = contentDescription, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 52.dp,
) = FamButton(text, onClick, modifier, icon, enabled, height, Fam.Accent, Fam.OnAccent, null)

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    contentColor: Color = Fam.Text,
) = FamButton(text, onClick, modifier, icon, enabled, height, Fam.Surface, contentColor, Fam.BorderStrong)

@Composable
private fun FamButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: ImageVector?,
    enabled: Boolean,
    height: Dp,
    container: Color,
    content: Color,
    border: Color?,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .heightIn(min = height)
            .clip(shape)
            .background(container)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
        Text(text, style = FamType.Button.copy(color = content))
    }
}

// ---------------- Inputs ----------------

@Composable
fun FamTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = FamType.Body,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    minHeight: Dp = 48.dp,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        textStyle = textStyle,
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else maxLines,
        cursorBrush = SolidColor(Fam.Accent),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        decorationBox = { inner ->
            Row(
                Modifier
                    .heightIn(min = minHeight)
                    .clip(shape)
                    .background(Fam.Surface)
                    .border(1.dp, Fam.BorderStrong, shape)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = textStyle.copy(color = Fam.TextMuted), maxLines = 1)
                    inner()
                }
                trailing?.invoke(this)
            }
        },
    )
}

/** Big touch-friendly two-option segmented control ("My code / Scan code"). */
@Composable
fun SegmentedTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Fam.Surface)
            .border(1.dp, Fam.Border, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) Fam.Accent else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = FamType.Button.copy(fontSize = 14.sp, color = if (on) Fam.OnAccent else Fam.TextSoft))
            }
        }
    }
}
