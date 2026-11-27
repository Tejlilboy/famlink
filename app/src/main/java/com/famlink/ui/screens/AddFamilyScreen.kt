package com.famlink.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.famlink.AppContainer
import com.famlink.crypto.SafetyNumber
import com.famlink.pairing.PairingRepository
import com.famlink.pairing.PeerInfo
import com.famlink.pairing.QrCode
import com.famlink.pairing.QrScanner
import com.famlink.ui.components.FamAvatar
import com.famlink.ui.components.FamIcons
import com.famlink.ui.components.FamTextField
import com.famlink.ui.components.IconSquareButton
import com.famlink.ui.components.MonoText
import com.famlink.ui.components.PrimaryButton
import com.famlink.ui.components.SecondaryButton
import com.famlink.ui.components.SecureBadge
import com.famlink.ui.components.SegmentedTabs
import com.famlink.ui.components.cornerBrackets
import com.famlink.ui.components.fadingScrollbar
import com.famlink.ui.theme.Fam
import com.famlink.ui.theme.FamType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How we learned about the person we're about to add. */
private enum class Via { QR, CODE_I_ENTERED, CODE_THEY_ENTERED }
private class Pending(val peer: PeerInfo, val via: Via, val code: String? = null)

@Composable
fun AddFamilyScreen(container: AppContainer, startOnScan: Boolean, onClose: () -> Unit, openChat: (String) -> Unit) {
    val repo = container.pairing
    val me = remember { repo.me() }
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableIntStateOf(if (startOnScan) 1 else 0) }
    var enteringCode by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pending?>(null) }
    var added by remember { mutableStateOf<Pending?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // ----- My pairing code session (A shows a code, B types it) -----
    var myCode by remember { mutableStateOf<String?>(null) }
    var codeExpiresAt by remember { mutableLongStateOf(0L) }
    val currentCode by rememberUpdatedState(myCode)
    DisposableEffect(Unit) {
        // Leaving the screen cancels an unused code (1 delete) so it can't be redeemed later.
        onDispose { currentCode?.let(repo::deleteCode) }
    }
    DisposableEffect(myCode) {
        val code = myCode
        val reg = code?.let {
            repo.listenForResponse(it) { peer ->
                if (pending == null && added == null) pending = Pending(peer, Via.CODE_THEY_ENTERED, it)
            }
        }
        onDispose { reg?.remove() }
    }

    fun cancelMyCode() {
        myCode?.let(repo::deleteCode)
        myCode = null
    }

    fun confirmAdd(p: Pending) {
        busy = true; error = null
        scope.launch {
            try {
                when (p.via) {
                    Via.QR -> repo.addContact(p.peer, verified = true)
                    Via.CODE_I_ENTERED -> {
                        repo.respondToCode(p.code!!) // tell them about me through the code doc
                        repo.addContact(p.peer, verified = false)
                    }
                    Via.CODE_THEY_ENTERED -> {
                        repo.addContact(p.peer, verified = false)
                        cancelMyCode() // single use
                    }
                }
                pending = null
                added = p
            } catch (e: Exception) {
                error = if (p.via == Via.CODE_I_ENTERED) "That code has expired or was already used." else "Couldn't add them. Try again."
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Fam.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconSquareButton(FamIcons.Close, "Close", onClose, outlined = false)
            Text("Add family", style = FamType.Title)
        }

        val p = pending
        val a = added
        when {
            a != null -> AddedView(
                a, onShowMyCode = { added = null; enteringCode = false; tab = 0 },
                onOpenChat = { openChat(a.peer.uid) }, onDone = onClose,
            )
            p != null -> ConfirmView(
                p, myKey = me.publicKey, busy = busy, error = error,
                onAdd = { confirmAdd(p) },
                onCancel = {
                    if (p.via == Via.CODE_THEY_ENTERED) cancelMyCode()
                    pending = null; error = null
                },
            )
            enteringCode -> EnterCodeView(
                onBack = { enteringCode = false; error = null },
                busy = busy, error = error,
                onSubmit = { input ->
                    val code = PairingRepository.normalizeCode(input)
                    if (code == null) { error = "Codes look like FAM-7K2Q-9XWD"; return@EnterCodeView }
                    busy = true; error = null
                    scope.launch {
                        val peer = repo.redeemCode(code)
                        busy = false
                        when {
                            peer == null -> error = "Code not found or expired. Ask for a new one."
                            peer.uid == me.uid -> error = "That's your own code."
                            else -> pending = Pending(peer, Via.CODE_I_ENTERED, code)
                        }
                    }
                },
            )
            else -> {
                SegmentedTabs(
                    listOf("My code", "Scan code"), tab, { tab = it },
                    Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                Box(Modifier.weight(1f)) {
                    if (tab == 0) {
                        MyCodeView(
                            me = me, code = myCode, expiresAt = codeExpiresAt, busy = busy, error = error,
                            onCreateCode = {
                                busy = true; error = null
                                scope.launch {
                                    try {
                                        myCode = repo.createCode()
                                        codeExpiresAt = System.currentTimeMillis() + PairingRepository.CODE_TTL_MS
                                    } catch (e: Exception) {
                                        error = "Couldn't create a code. Are you online?"
                                    } finally { busy = false }
                                }
                            },
                            onExpired = { cancelMyCode() },
                        )
                    } else {
                        ScanView(
                            onQr = { text ->
                                val peer = PeerInfo.fromQrText(text)
                                when {
                                    peer == null -> error = "That isn't a FamLink code."
                                    peer.uid == me.uid -> error = "That's your own code."
                                    else -> { error = null; pending = Pending(peer, Via.QR) }
                                }
                            },
                            error = error,
                            onEnterCode = { enteringCode = true; error = null },
                        )
                    }
                }
            }
        }
        if (a == null && p == null) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(FamIcons.Lock, null, tint = Fam.TextMuted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.size(8.dp))
                Text("Your private key never leaves this device", style = FamType.Small.copy(fontSize = 12.sp))
            }
        }
    }
}

@Composable
private fun MyCodeView(
    me: PeerInfo,
    code: String?,
    expiresAt: Long,
    busy: Boolean,
    error: String?,
    onCreateCode: () -> Unit,
    onExpired: () -> Unit,
) {
    val context = LocalContext.current
    val scroll = rememberScrollState()
    val qrText = remember(me) { me.toQrText() }
    Column(
        Modifier.fillMaxSize().fadingScrollbar(scroll).verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(28.dp))
                .background(Fam.Surface)
                .border(1.dp, Fam.BorderStrong, RoundedCornerShape(28.dp))
                .cornerBrackets(Fam.Accent, length = 28.dp, radius = 28.dp)
                .padding(22.dp)
        ) {
            QrCode(
                qrText,
                modifier = Modifier
                    .size(230.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .semantics { contentDescription = "Your pairing QR code" },
                dark = Fam.Background,
                light = Fam.Text,
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${me.name} · ${Build.MODEL}", style = FamType.Heading, textAlign = TextAlign.Center)
            Text(
                "Have your family member open FamLink and scan this. Then scan theirs back.",
                style = FamType.Small.copy(fontSize = 14.sp), textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 300.dp),
            )
        }

        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Fam.SecureBg).border(1.dp, Fam.SecureBorder, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonoText("NO CAMERA? USE CODE", color = Fam.SecureText, modifier = Modifier.weight(1f))
                if (code != null) {
                    IconSquareButton(FamIcons.Copy, "Copy pairing code", onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("FamLink pairing code", code))
                    }, tint = Fam.SecureText, size = 44.dp)
                }
            }
            if (code == null) {
                Text("Make a one-time code they can type in instead.", style = FamType.Small)
                SecondaryButton(if (busy) "Creating…" else "Create code", onCreateCode, icon = FamIcons.Hash, enabled = !busy)
            } else {
                Text(code, style = FamType.Mono.copy(fontSize = 26.sp, color = Fam.Text, letterSpacing = 3.sp))
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(code) {
                    while (now < expiresAt) { delay(1000); now = System.currentTimeMillis() }
                    onExpired()
                }
                val left = ((expiresAt - now) / 1000).coerceAtLeast(0)
                Text("Expires in ${left / 60}:${(left % 60).toString().padStart(2, '0')} · single use", style = FamType.Small.copy(fontSize = 12.sp))
                Text("Waiting for them to enter it…", style = FamType.Small.copy(fontSize = 12.sp, color = Fam.SecureText))
            }
            error?.let { Text(it, style = FamType.Small.copy(color = Fam.Danger)) }
        }
    }
}

@Composable
private fun ScanView(onQr: (String) -> Unit, error: String?, onEnterCode: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxSize().fadingScrollbar(scroll).verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(
            Modifier
                .size(width = 300.dp, height = 360.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color0D1218)
                .border(1.dp, Fam.BorderStrong, RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (granted) QrScanner(onQrText = onQr)
            else Text(
                if (asked) "Camera permission is off. You can use a code instead." else "Waiting for camera permission…",
                style = FamType.Small, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp),
            )
            // Viewfinder overlay
            Box(Modifier.size(210.dp).cornerBrackets(Fam.Accent, length = 40.dp, radius = 18.dp)) {
                if (granted) {
                    val t = rememberInfiniteTransition(label = "scan")
                    val y by t.animateFloat(
                        0f, 1f,
                        infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
                        label = "scanline",
                    )
                    Box(
                        Modifier
                            .padding(horizontal = 12.dp)
                            .fillMaxWidth()
                            .offset { IntOffset(0, (20 + 168 * y).dp.roundToPx()) }
                            .height(2.dp)
                            .shadow(8.dp, spotColor = Fam.Accent, ambientColor = Fam.Accent)
                            .background(Fam.Accent)
                    )
                }
            }
            MonoText(
                "POINT AT A FAMLINK CODE", color = Fam.SecureText,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
            )
        }
        Text(
            "Point the camera at their FamLink code. You'll see a safety number before they're added.",
            style = FamType.Small.copy(fontSize = 14.sp), textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 300.dp),
        )
        error?.let { Text(it, style = FamType.Small.copy(color = Fam.Danger), textAlign = TextAlign.Center) }
        SecondaryButton("Enter code instead", onEnterCode, icon = FamIcons.Hash)
    }
}

private val Color0D1218 = androidx.compose.ui.graphics.Color(0xFF0D1218)

@Composable
private fun EnterCodeView(onBack: () -> Unit, busy: Boolean, error: String?, onSubmit: (String) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MonoText("ENTER PAIRING CODE", color = Fam.Accent, style = FamType.MonoLabel)
        Text("Ask them to tap My code → Create code, then type it here.", style = FamType.Body.copy(color = Fam.TextMuted))
        FamTextField(
            value = input,
            onValueChange = { input = it.uppercase().take(16) },
            placeholder = "FAM-XXXX-XXXX",
            modifier = Modifier.fillMaxWidth(),
            textStyle = FamType.Mono.copy(fontSize = 22.sp, color = Fam.Text, letterSpacing = 2.sp),
            minHeight = 60.dp,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { if (!busy) onSubmit(input) }),
        )
        error?.let { Text(it, style = FamType.Small.copy(color = Fam.Danger)) }
        PrimaryButton(if (busy) "Checking…" else "Find", { onSubmit(input) }, enabled = !busy && input.isNotBlank(), modifier = Modifier.fillMaxWidth())
        SecondaryButton("Back to scanning", onBack, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ConfirmView(p: Pending, myKey: ByteArray, busy: Boolean, error: String?, onAdd: () -> Unit, onCancel: () -> Unit) {
    val scroll = rememberScrollState()
    val number = remember(p) { SafetyNumber.forPair(myKey, p.peer.publicKey) }
    val inPerson = p.via == Via.QR
    Column(
        Modifier.fillMaxSize().fadingScrollbar(scroll).verticalScroll(scroll).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        FamAvatar(p.peer.name, p.peer.avatar, size = 96.dp)
        Text(p.peer.name, style = FamType.Display.copy(fontSize = 28.sp), textAlign = TextAlign.Center)
        if (inPerson) SecureBadge("SCANNED IN PERSON", icon = FamIcons.ShieldCheck)
        else MonoText("VIA PAIRING CODE · COMPARE THE NUMBER", color = Fam.Amber)
        SafetyNumberCard(number)
        Text(
            if (inPerson) "Their key came straight from their screen, so nobody could swap it. " +
                "Add them, then let them scan your code too."
            else "Read these digits with ${p.peer.name}, in person or on a call. " +
                "If theirs match, you're really talking to ${p.peer.name}.",
            style = FamType.Small.copy(fontSize = 14.sp), textAlign = TextAlign.Center,
        )
        error?.let { Text(it, style = FamType.Small.copy(color = Fam.Danger), textAlign = TextAlign.Center) }
        PrimaryButton(if (busy) "Adding…" else "Add ${p.peer.name}", onAdd, enabled = !busy, icon = FamIcons.Plus, modifier = Modifier.fillMaxWidth(), height = 56.dp)
        SecondaryButton("Cancel", onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun AddedView(p: Pending, onShowMyCode: () -> Unit, onOpenChat: () -> Unit, onDone: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
    ) {
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(Fam.SecureBg).border(1.dp, Fam.SecureBorder, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(FamIcons.Check, null, tint = Fam.Accent, modifier = Modifier.size(36.dp)) }
        Text("${p.peer.name} added", style = FamType.Display.copy(fontSize = 28.sp), textAlign = TextAlign.Center)
        if (p.via == Via.QR) {
            Text(
                "Now let ${p.peer.name} scan YOUR code, so they can message you back. Both phones need to scan.",
                style = FamType.Body.copy(color = Fam.TextMuted), textAlign = TextAlign.Center,
            )
            PrimaryButton("Show my code", onShowMyCode, icon = FamIcons.Scan, modifier = Modifier.fillMaxWidth(), height = 56.dp)
            SecondaryButton("Open chat", onOpenChat, modifier = Modifier.fillMaxWidth())
        } else {
            Text(
                "You're connected. When you can, compare safety numbers with ${p.peer.name} from the Family tab.",
                style = FamType.Body.copy(color = Fam.TextMuted), textAlign = TextAlign.Center,
            )
            PrimaryButton("Open chat", onOpenChat, icon = FamIcons.Chat, modifier = Modifier.fillMaxWidth(), height = 56.dp)
        }
        SecondaryButton("Done", onDone, modifier = Modifier.fillMaxWidth())
    }
}
