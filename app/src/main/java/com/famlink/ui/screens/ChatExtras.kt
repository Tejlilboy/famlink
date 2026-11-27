package com.famlink.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.famlink.chat.ChatRepository
import com.famlink.chat.SharedLocation
import com.famlink.chat.VoicePlayer
import com.famlink.chat.VoiceRecorder
import com.famlink.data.MessageEntity
import com.famlink.ui.components.FamIcons
import com.famlink.ui.components.IconSquareButton
import com.famlink.ui.components.MonoText
import com.famlink.ui.components.PrimaryButton
import com.famlink.ui.components.SecondaryButton
import com.famlink.ui.components.gridBackground
import com.famlink.ui.theme.Fam
import com.famlink.ui.theme.FamType

fun formatDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

private fun bubbleShape(mine: Boolean) =
    if (mine) RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)

// ---------------- Voice note ----------------

@Composable
fun VoiceBubble(
    m: MessageEntity,
    player: VoicePlayer,
    failed: Boolean,
    onRetry: () -> Unit,
    onLongPress: () -> Unit,
) {
    val mine = m.fromMe
    val shape = bubbleShape(mine)
    val duration = ChatRepository.durationOf(m)
    val path = m.mediaPath
    val ready = !path.isNullOrEmpty()
    val playing = player.playingId == m.id
    val fg = if (mine && !failed) Fam.OnAccent else Fam.Text
    val progress = if (playing && duration > 0) (player.positionMs / duration.toFloat()).coerceIn(0f, 1f) else 0f

    Row(
        Modifier
            .width(240.dp)
            .clip(shape)
            .background(if (mine && !failed) Fam.Accent else Fam.SurfaceRaised)
            .border(1.dp, if (failed) Fam.Danger else if (mine) Fam.Accent else Fam.BorderStrong, shape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (failed) "Retry" else if (playing) "Pause" else "Play voice message",
                onLongClickLabel = "React",
                onLongClick = onLongPress,
            ) { if (failed) onRetry() else if (path != null && ready) player.toggle(m.id, path) }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(if (mine && !failed) Fam.OnAccent.copy(alpha = 0.12f) else Fam.Surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (playing) FamIcons.Pause else FamIcons.Play, null, tint = fg, modifier = Modifier.size(20.dp).alpha(if (ready) 1f else 0.4f))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(fg.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(fg))
            }
            val label = when {
                path == "" -> "UNAVAILABLE"
                !ready -> "LOADING…"
                playing -> "${formatDuration(player.positionMs.toLong())} / ${formatDuration(duration)}"
                else -> "VOICE · ${formatDuration(duration)}"
            }
            MonoText(label, color = fg.copy(alpha = 0.8f), style = FamType.Mono.copy(fontSize = 10.sp))
        }
    }
}

// ---------------- Location ----------------

@Composable
fun LocationBubble(
    m: MessageEntity,
    senderName: String,
    failed: Boolean,
    onRetry: () -> Unit,
    onLongPress: () -> Unit,
) {
    val context = LocalContext.current
    val loc = SharedLocation.fromJson(m.extra)
    val shape = bubbleShape(m.fromMe)
    Column(
        Modifier
            .width(240.dp)
            .clip(shape)
            .background(Fam.SurfaceRaised)
            .border(1.dp, if (failed) Fam.Danger else if (m.fromMe) Fam.Accent else Fam.BorderStrong, shape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (failed) "Retry" else "Open in Maps",
                onLongClickLabel = "React",
                onLongClick = onLongPress,
            ) { if (failed) onRetry() else loc?.openInMaps(context, senderName) },
    ) {
        // A stylised "map": the app's grid texture with a pin. (No map SDK, no tracking.)
        Box(
            Modifier.fillMaxWidth().height(110.dp).background(Fam.Background).gridBackground(spacing = 16.dp, color = Fam.Divider),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Fam.SecureBg).border(1.5.dp, Fam.Accent, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(FamIcons.MapPin, null, tint = Fam.Accent, modifier = Modifier.size(26.dp)) }
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (m.fromMe) "You shared your location" else "$senderName's location", style = FamType.BodyStrong.copy(fontSize = 15.sp))
            if (loc != null) {
                MonoText("%.5f, %.5f · ±%d M".format(loc.lat, loc.lng, loc.accuracyM))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(FamIcons.External, null, tint = Fam.Accent, modifier = Modifier.size(14.dp))
                    Text("Open in Maps", style = FamType.Button.copy(fontSize = 13.sp, color = Fam.Accent))
                }
            }
        }
    }
}

@Composable
fun LocationDialog(found: SharedLocation?, failed: Boolean, contactName: String, onSend: () -> Unit, onCancel: () -> Unit) {
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Fam.Surface)
                .border(1.dp, Fam.BorderStrong, RoundedCornerShape(24.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(FamIcons.MapPin, null, tint = Fam.Accent, modifier = Modifier.size(36.dp))
            when {
                failed -> {
                    Text("Couldn't find your location", style = FamType.Heading)
                    Text("Check that Location is turned on in Settings, then try again.", style = FamType.Small.copy(fontSize = 14.sp))
                }
                found == null -> {
                    Text("Finding your location…", style = FamType.Heading)
                    MonoText("THIS CAN TAKE A FEW SECONDS")
                }
                else -> {
                    Text("Send your location to $contactName?", style = FamType.Heading)
                    MonoText("ACCURATE TO ±${found.accuracyM} M · SENT ONCE, NOT TRACKED", color = Fam.SecureText)
                    PrimaryButton("Send location", onSend, icon = FamIcons.SendUp, modifier = Modifier.fillMaxWidth(), height = 56.dp)
                }
            }
            SecondaryButton("Cancel", onCancel, modifier = Modifier.fillMaxWidth())
        }
    }
}

// ---------------- Reactions ----------------

@Composable
fun ReactionChips(m: MessageEntity) {
    val items = listOfNotNull(m.theirReaction?.let { it to false }, m.myReaction?.let { it to true })
    if (items.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (id, mine) ->
            val icon = FamIcons.reactionIcon(id) ?: return@forEach
            Box(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Fam.Surface)
                    .border(1.dp, if (mine) Fam.Accent else Fam.BorderStrong, RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) { Icon(icon, contentDescription = if (mine) "Your reaction: $id" else "Their reaction: $id", tint = if (mine) Fam.Accent else Fam.Text, modifier = Modifier.size(14.dp)) }
        }
    }
}

/** Shown above the composer after a long-press on a bubble. Big buttons for small fingers. */
@Composable
fun ReactionBar(current: String?, onPick: (String?) -> Unit, onClose: () -> Unit) {
    BarFrame {
        MonoText("REACT", color = Fam.SecureText)
        Spacer(Modifier.weight(1f))
        ChatRepository.REACTIONS.forEach { id ->
            val on = id == current
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (on) Fam.Accent else Fam.Surface)
                    .border(1.dp, if (on) Fam.Accent else Fam.Border, RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClickLabel = id) { onPick(if (on) null else id) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(FamIcons.reactionIcon(id)!!, contentDescription = id, tint = if (on) Fam.OnAccent else Fam.Text, modifier = Modifier.size(22.dp))
            }
        }
        IconSquareButton(FamIcons.Close, "Close", onClose, outlined = false)
    }
}

@Composable
fun AttachBar(onPhoto: () -> Unit, onLocation: () -> Unit) {
    BarFrame {
        SecondaryButton("Photo", onPhoto, icon = FamIcons.Photo, modifier = Modifier.weight(1f))
        SecondaryButton("My location", onLocation, icon = FamIcons.MapPin, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun BarFrame(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Column(Modifier.background(Fam.Bars)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Fam.Divider))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

// ---------------- Recording ----------------

@Composable
fun RecordingBar(elapsedMs: Long, onCancel: () -> Unit, onSend: () -> Unit) {
    val pulse by rememberInfiniteTransition(label = "rec").animateFloat(
        1f, 0.3f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "dot",
    )
    Column(Modifier.background(Fam.Bars)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Fam.Divider))
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconSquareButton(FamIcons.Trash, "Cancel recording", onCancel, tint = Fam.Danger)
            Row(
                Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Fam.Surface)
                    .border(1.dp, Fam.BorderStrong, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(10.dp).alpha(pulse).clip(CircleShape).background(Color(0xFFFF5C6C)))
                MonoText("REC ${formatDuration(elapsedMs)} / ${formatDuration(VoiceRecorder.MAX_MS)}", color = Fam.Text, style = FamType.Mono.copy(fontSize = 13.sp))
            }
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Fam.Accent)
                    .clickable(role = Role.Button, onClickLabel = "Send voice message", onClick = onSend),
                contentAlignment = Alignment.Center,
            ) { Icon(FamIcons.SendUp, "Send voice message", tint = Fam.OnAccent, modifier = Modifier.size(20.dp)) }
        }
    }
}
