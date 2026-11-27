package com.famlink.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.famlink.chat.Photos
import com.famlink.data.MessageEntity
import com.famlink.ui.components.FamIcons
import com.famlink.ui.components.IconSquareButton
import com.famlink.ui.components.MonoText
import com.famlink.ui.components.PrimaryButton
import com.famlink.ui.components.SecondaryButton
import com.famlink.ui.theme.Fam
import com.famlink.ui.theme.FamType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Decodes off the main thread so scrolling stays smooth. */
@Composable
private fun rememberFileBitmap(photos: Photos, path: String?, maxSide: Int): ImageBitmap? {
    val bmp by produceState<ImageBitmap?>(null, path, maxSide) {
        value = if (path.isNullOrEmpty()) null
        else withContext(Dispatchers.IO) { photos.decode(path, maxSide)?.asImageBitmap() }
    }
    return bmp
}

/** A photo inside a chat bubble. Shows a blurred preview until the full photo is downloaded. */
@Composable
fun PhotoBubble(
    m: MessageEntity,
    photos: Photos,
    failed: Boolean,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
    onLongPress: () -> Unit,
    maxWidth: Dp = 260.dp,
) {
    val shape = if (m.fromMe) RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
    val ratio = if (m.width > 0 && m.height > 0) (m.width.toFloat() / m.height).coerceIn(0.6f, 1.6f) else 1f
    val full = rememberFileBitmap(photos, m.mediaPath, 900)
    val thumb = remember(m.id) { m.thumb?.let { photos.decodeThumb(it)?.asImageBitmap() } }
    val path = m.mediaPath

    Box(
        Modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(shape)
            .background(Fam.SurfaceRaised)
            .border(1.dp, if (failed) Fam.Danger else Fam.BorderStrong, shape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (failed) "Retry" else "View photo",
                onLongClickLabel = "React",
                onLongClick = onLongPress,
            ) { if (failed) onRetry() else if (!path.isNullOrEmpty() && full != null) onOpen(path) },
        contentAlignment = Alignment.Center,
    ) {
        if (full != null) {
            Image(full, contentDescription = "Photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            // blur() works on Android 12+; on older versions the tiny preview just looks soft.
            thumb?.let {
                Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(16.dp))
            }
            val label = if (path == "") "PHOTO UNAVAILABLE" else "LOADING PHOTO…"
            Box(
                Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0xB307090D)).padding(horizontal = 12.dp, vertical = 6.dp)
            ) { MonoText(label, color = Fam.SecureText) }
        }
    }
}

/** "Send this photo to X?" with a preview, so a mis-tap doesn't send the wrong picture. */
@Composable
fun SendPhotoDialog(uri: Uri, photos: Photos, contactName: String, onSend: () -> Unit, onCancel: () -> Unit) {
    val preview by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { photos.preview(uri, 1080)?.asImageBitmap() }
    }
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Fam.Surface)
                .border(1.dp, Fam.BorderStrong, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Send to $contactName?", style = FamType.Heading)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 420.dp).clip(RoundedCornerShape(16.dp)).background(Fam.Background),
                contentAlignment = Alignment.Center,
            ) {
                val p = preview
                if (p != null) Image(p, contentDescription = "Photo to send", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
                else MonoText("LOADING…")
            }
            MonoText("LOCATION & CAMERA INFO ARE REMOVED", color = Fam.SecureText)
            PrimaryButton("Send photo", onSend, icon = FamIcons.SendUp, enabled = preview != null, modifier = Modifier.fillMaxWidth(), height = 56.dp)
            SecondaryButton("Cancel", onCancel, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Full-screen photo with pinch-to-zoom and an explicit "Save to gallery". */
@Composable
fun PhotoViewer(path: String, photos: Photos, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bmp = rememberFileBitmap(photos, path, 2048)
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    fun save() {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { photos.saveToGallery(path) }
            Toast.makeText(context, if (ok) "Saved to Pictures/FamLink" else "Couldn't save the photo", Toast.LENGTH_SHORT).show()
        }
    }
    // Android 8–9 need storage permission to write to the gallery; 10+ don't.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) save() else Toast.makeText(context, "Storage permission is needed to save", Toast.LENGTH_SHORT).show()
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            bmp?.let {
                Image(
                    it, contentDescription = "Photo", contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset = if (scale == 1f) Offset.Zero else offset + pan
                            }
                        }
                        .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
                )
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquareButton(FamIcons.Close, "Close", onClose)
                Spacer(Modifier.weight(1f))
                SecondaryButton("Save to gallery", {
                    if (Build.VERSION.SDK_INT < 29 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                    ) permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else save()
                }, icon = FamIcons.Copy, height = 44.dp)
            }
            Text(
                "Pinch to zoom",
                style = FamType.Small.copy(fontSize = 12.sp, color = Fam.TextMuted),
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
            )
        }
    }
}

