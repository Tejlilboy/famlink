package com.famlink.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.famlink.AppContainer
import com.famlink.chat.ChatRepository
import com.famlink.chat.SharedLocation
import com.famlink.chat.VoicePlayer
import com.famlink.chat.VoiceRecorder
import com.famlink.data.Avatar
import com.famlink.data.ContactEntity
import com.famlink.data.MessageEntity
import com.famlink.push.Notifications
import com.famlink.ui.components.FamAvatar
import com.famlink.ui.components.FamIcons
import com.famlink.ui.components.FamTextField
import com.famlink.ui.components.IconSquareButton
import com.famlink.ui.components.MonoText
import com.famlink.ui.components.SecureBadge
import com.famlink.ui.components.dotBackground
import com.famlink.ui.components.fadingScrollbar
import com.famlink.ui.theme.Fam
import com.famlink.ui.theme.FamType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** State of the "share my location" flow. */
private sealed interface LocFlow {
    data object Finding : LocFlow
    data object Failed : LocFlow
    data class Found(val loc: SharedLocation) : LocFlow
}

@Composable
fun ConversationScreen(container: AppContainer, contactUid: String, onBack: () -> Unit, openContact: () -> Unit) {
    val contact by remember(contactUid) { container.db.contacts().observe(contactUid) }.collectAsStateWithLifecycle(null)
    val messages by remember(contactUid) { container.chat.conversation(contactUid) }.collectAsStateWithLifecycle(emptyList())
    var draft by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val list = rememberLazyListState()
    val chat = container.chat

    var attachOpen by remember { mutableStateOf(false) }
    var reactingTo by remember { mutableStateOf<MessageEntity?>(null) }
    var pickedPhoto by remember { mutableStateOf<Uri?>(null) }
    var viewing by remember { mutableStateOf<String?>(null) }
    var locFlow by remember { mutableStateOf<LocFlow?>(null) }

    // Voice notes
    val recorder = remember { VoiceRecorder(context) }
    val player = remember { VoicePlayer() }
    var recording by remember { mutableStateOf(false) }
    var recStart by remember { mutableLongStateOf(0L) }
    var recElapsed by remember { mutableLongStateOf(0L) }
    DisposableEffect(Unit) { onDispose { recorder.cancel(); player.stop() } }
    LaunchedEffect(player.playingId) { while (player.playingId != null) { player.poll(); delay(100) } }

    val c = contact

    fun startRecording() {
        player.stop()
        if (recorder.start()) { recording = true; recStart = System.currentTimeMillis(); recElapsed = 0 }
        else Toast.makeText(context, "Couldn't use the microphone", Toast.LENGTH_SHORT).show()
    }
    fun finishRecording(send: Boolean) {
        if (!recording) return
        recording = false
        if (!send) { recorder.cancel(); return }
        val result = recorder.stop()
        if (result == null) Toast.makeText(context, "Hold on a bit longer to record", Toast.LENGTH_SHORT).show()
        else if (c != null) scope.launch { runCatching { chat.sendVoice(c, result.first, result.second) } }
    }
    LaunchedEffect(recording) {
        while (recording) {
            recElapsed = System.currentTimeMillis() - recStart
            if (recElapsed >= VoiceRecorder.MAX_MS) finishRecording(send = true)
            delay(200)
        }
    }
    BackHandler(enabled = recording || attachOpen || reactingTo != null) {
        when {
            recording -> finishRecording(send = false)
            else -> { attachOpen = false; reactingTo = null }
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else Toast.makeText(context, "Microphone permission is needed for voice messages", Toast.LENGTH_SHORT).show()
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedPhoto = uri
    }
    fun findLocation() {
        locFlow = LocFlow.Finding
        scope.launch {
            val loc = SharedLocation.current(context)
            if (locFlow == LocFlow.Finding) locFlow = if (loc != null) LocFlow.Found(loc) else LocFlow.Failed
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) findLocation()
        else Toast.makeText(context, "Location permission is needed to share where you are", Toast.LENGTH_SHORT).show()
    }

    // Opening the chat marks it read (sends one "read" receipt) and clears its notification.
    LaunchedEffect(contactUid, messages.size) {
        chat.markRead(contactUid)
        Notifications.cancel(context, contactUid)
        if (list.firstVisibleItemIndex <= 1) list.animateScrollToItem(0)
    }
    LaunchedEffect(contactUid) { chat.retryMediaDownloads() }

    Column(Modifier.fillMaxSize().background(Fam.Background).imePadding()) {
        ConversationHeader(c, onBack, openContact)

        LazyColumn(
            state = list,
            reverseLayout = true, // newest at the bottom, stays pinned there as messages arrive
            modifier = Modifier.weight(1f).fillMaxWidth().dotBackground().fadingScrollbar(list, reverse = true),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // messages are newest-first; with reverseLayout index 0 is drawn at the bottom.
            itemsIndexed(messages, key = { _, m -> m.id }) { i, m ->
                val newer = messages.getOrNull(i - 1)
                val older = messages.getOrNull(i + 1)
                val showMeta = newer == null || newer.fromMe != m.fromMe || newer.sentAt - m.sentAt > 5 * 60_000
                val showDay = older == null || localDate(older.sentAt) != localDate(m.sentAt)
                Column(Modifier.fillMaxWidth()) {
                    if (showDay) {
                        MonoText(formatDayLabel(m.sentAt), modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp))
                    }
                    MessageItem(
                        m = m,
                        showMeta = showMeta,
                        contactName = c?.displayName ?: "",
                        container = container,
                        player = player,
                        onRetry = { if (c != null) scope.launch { chat.retry(c, m) } },
                        onOpenPhoto = { viewing = it },
                        onLongPress = { attachOpen = false; reactingTo = m },
                    )
                }
            }
            item {
                Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
                    SecureBadge("MESSAGES ARE END-TO-END ENCRYPTED", small = true)
                }
            }
        }

        val target = reactingTo
        when {
            recording -> RecordingBar(recElapsed, onCancel = { finishRecording(send = false) }, onSend = { finishRecording(send = true) })
            else -> {
                if (target != null) {
                    ReactionBar(
                        current = target.myReaction,
                        onPick = { r -> scope.launch { chat.react(target, r) }; reactingTo = null },
                        onClose = { reactingTo = null },
                    )
                } else if (attachOpen) {
                    AttachBar(
                        onPhoto = {
                            attachOpen = false
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onLocation = {
                            attachOpen = false
                            val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
                            if (granted) findLocation()
                            else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        },
                    )
                }
                Composer(
                    draft = draft,
                    onDraft = { draft = it.take(ChatRepository.MAX_BODY) },
                    placeholder = "Message ${c?.displayName ?: ""}".trim(),
                    attachOpen = attachOpen,
                    onAttach = { reactingTo = null; attachOpen = !attachOpen },
                    onMic = {
                        attachOpen = false
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
                        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onSend = {
                        val text = draft
                        if (c != null && text.isNotBlank()) {
                            draft = ""
                            scope.launch { chat.send(c, text) }
                        }
                    },
                )
            }
        }
    }

    // ----- Dialogs -----
    val photo = pickedPhoto
    if (photo != null && c != null) {
        SendPhotoDialog(
            uri = photo, photos = container.photos, contactName = c.displayName,
            onSend = {
                pickedPhoto = null
                scope.launch {
                    runCatching { chat.sendPhoto(c, photo) }
                        .onFailure { Toast.makeText(context, "Couldn't use that photo", Toast.LENGTH_SHORT).show() }
                }
            },
            onCancel = { pickedPhoto = null },
        )
    }
    viewing?.let { path -> PhotoViewer(path, container.photos, onClose = { viewing = null }) }
    locFlow?.let { flow ->
        LocationDialog(
            found = (flow as? LocFlow.Found)?.loc,
            failed = flow == LocFlow.Failed,
            contactName = c?.displayName ?: "",
            onSend = {
                val loc = (flow as? LocFlow.Found)?.loc
                locFlow = null
                if (c != null && loc != null) scope.launch { chat.sendLocation(c, loc) }
            },
            onCancel = { locFlow = null },
        )
    }
}

@Composable
private fun ConversationHeader(c: ContactEntity?, onBack: () -> Unit, openContact: () -> Unit) {
    Column(Modifier.background(Fam.Bars)) {
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconSquareButton(FamIcons.Back, "Back to chats", onBack, outlined = false)
            if (c != null) FamAvatar(c.displayName, Avatar.decode(c.avatar), size = 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(c?.displayName ?: "", style = FamType.BodyStrong, maxLines = 1)
                // No online/typing presence (each update would cost a Firestore write).
                MonoText(
                    if (c?.verified == true) "VERIFIED · E2E" else "NOT VERIFIED · TAP SHIELD",
                    color = if (c?.verified == true) Fam.Accent else Fam.Amber,
                )
            }
            IconSquareButton(
                if (c?.verified == true) FamIcons.ShieldCheck else FamIcons.Shield,
                "Verify safety number", openContact,
                tint = if (c?.verified == true) Fam.SecureText else Fam.Amber,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Fam.Divider))
    }
}

@Composable
private fun MessageItem(
    m: MessageEntity,
    showMeta: Boolean,
    contactName: String,
    container: AppContainer,
    player: VoicePlayer,
    onRetry: () -> Unit,
    onOpenPhoto: (String) -> Unit,
    onLongPress: () -> Unit,
) {
    val mine = m.fromMe
    val failed = m.status == MessageEntity.FAILED
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.fillMaxWidth(0.78f), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
            when (m.kind) {
                MessageEntity.PHOTO -> PhotoBubble(m, container.photos, failed, onOpenPhoto, onRetry, onLongPress)
                MessageEntity.VOICE -> VoiceBubble(m, player, failed, onRetry, onLongPress)
                MessageEntity.LOCATION -> LocationBubble(m, if (mine) "Me" else contactName, failed, onRetry, onLongPress)
                else -> TextBubble(m, failed, onRetry, onLongPress)
            }
        }
        ReactionChips(m)
        if (showMeta || failed) {
            val time = formatTime(m.sentAt)
            val label = when {
                failed -> "NOT SENT · TAP TO RETRY"
                !mine -> time
                m.status == MessageEntity.SENDING -> "$time · SENDING"
                m.status == MessageEntity.READ -> "$time · READ"
                m.status == MessageEntity.DELIVERED -> "$time · DELIVERED"
                else -> "$time · SENT"
            }
            val color = when {
                failed -> Fam.Danger
                mine && m.status == MessageEntity.READ -> Fam.Accent
                else -> Fam.TextMuted
            }
            MonoText(label, color = color, style = FamType.Mono.copy(fontSize = 10.sp))
        }
    }
}

@Composable
private fun TextBubble(m: MessageEntity, failed: Boolean, onRetry: () -> Unit, onLongPress: () -> Unit) {
    val mine = m.fromMe
    val shape = if (mine) RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
    Box(
        Modifier
            .clip(shape)
            .then(
                if (mine) Modifier.background(if (failed) Fam.Surface else Fam.Accent)
                    .then(if (failed) Modifier.border(1.dp, Fam.Danger, shape) else Modifier)
                else Modifier.background(Fam.SurfaceRaised).border(1.dp, Fam.BorderStrong, shape)
            )
            .combinedClickable(
                onClickLabel = if (failed) "Retry" else null,
                onLongClickLabel = "React",
                onLongClick = onLongPress,
            ) { if (failed) onRetry() }
            .padding(horizontal = 15.dp, vertical = 11.dp),
    ) {
        Text(m.body, style = FamType.Body.copy(color = if (mine && !failed) Fam.OnAccent else Fam.Text, lineHeight = 21.sp))
    }
}

@Composable
private fun Composer(
    draft: String,
    onDraft: (String) -> Unit,
    placeholder: String,
    attachOpen: Boolean,
    onAttach: () -> Unit,
    onMic: () -> Unit,
    onSend: () -> Unit,
) {
    Column(Modifier.background(Fam.Bars)) {
        if (!attachOpen) Box(Modifier.fillMaxWidth().height(1.dp).background(Fam.Divider))
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconSquareButton(
                if (attachOpen) FamIcons.Close else FamIcons.Plus,
                if (attachOpen) "Close attachments" else "Send a photo or location",
                onAttach, tint = if (attachOpen) Fam.Text else Fam.TextMuted, modifier = Modifier.padding(bottom = 1.dp),
            )
            FamTextField(
                value = draft,
                onValueChange = onDraft,
                placeholder = placeholder,
                modifier = Modifier.weight(1f),
                singleLine = false,
                maxLines = 5,
                minHeight = 46.dp,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            // Empty box -> microphone (voice note). Typed text -> send (up arrow, as in the design).
            val hasText = draft.isNotBlank()
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (hasText) Fam.Accent else Fam.Surface)
                    .then(if (hasText) Modifier else Modifier.border(1.dp, Fam.Border, RoundedCornerShape(16.dp)))
                    .clickable(role = Role.Button, onClickLabel = if (hasText) "Send" else "Record voice message", onClick = if (hasText) onSend else onMic),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (hasText) FamIcons.SendUp else FamIcons.Mic,
                    if (hasText) "Send" else "Record voice message",
                    tint = if (hasText) Fam.OnAccent else Fam.Text,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
