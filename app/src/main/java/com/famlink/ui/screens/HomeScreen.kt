package com.famlink.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.famlink.AppContainer
import com.famlink.crypto.SafetyNumber
import com.famlink.data.Avatar
import com.famlink.data.ChatSummary
import com.famlink.data.ContactEntity
import com.famlink.ui.components.FamAvatar
import com.famlink.ui.components.FamIcons
import com.famlink.ui.components.FamilyOnlyNote
import com.famlink.ui.components.IconSquareButton
import com.famlink.ui.components.MonoText
import com.famlink.ui.components.SecureBadge
import com.famlink.ui.components.fadingScrollbar
import com.famlink.ui.components.gridBackground
import com.famlink.ui.theme.Fam
import com.famlink.ui.theme.FamType

private enum class Tab(val label: String, val icon: ImageVector) {
    Chats("Chats", FamIcons.Chat), Family("Family", FamIcons.Family), Security("Security", FamIcons.Lock)
}

@Composable
fun HomeScreen(
    container: AppContainer,
    openChat: (String) -> Unit,
    openContact: (String) -> Unit,
    addFamily: (scan: Boolean) -> Unit,
    editProfile: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val deviceCount by container.db.contacts().observeCount().collectAsStateWithLifecycle(0)

    // Android 13+: ask once for permission to show "New message from ..." notifications.
    val context = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Column(Modifier.fillMaxSize().background(Fam.Background)) {
        Box(Modifier.weight(1f).fillMaxWidth().gridBackground()) {
            when (Tab.entries[tab]) {
                Tab.Chats -> ChatsTab(container, deviceCount + 1, openChat, addFamily, editProfile)
                Tab.Family -> FamilyTab(container, openContact)
                Tab.Security -> SecurityTab(container, deviceCount + 1)
            }
            if (Tab.entries[tab] != Tab.Security) {
                AddFamilyFab(
                    onClick = { addFamily(false) },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 20.dp),
                )
            }
        }
        BottomNav(selected = tab, onSelect = { tab = it })
    }
}

@Composable
private fun Header(title: String, deviceCount: Int, actions: @Composable () -> Unit = {}) {
    Column(
        Modifier.statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MonoText("FAMLINK", color = Fam.Accent, style = FamType.MonoLabel, modifier = Modifier.weight(1f))
            actions()
        }
        Text(title, style = FamType.Display)
        SecureBadge("E2E ENCRYPTED · $deviceCount ${if (deviceCount == 1) "DEVICE" else "DEVICES"}")
    }
}

// ---------------- Chats ----------------

@Composable
private fun ChatsTab(
    container: AppContainer,
    deviceCount: Int,
    openChat: (String) -> Unit,
    addFamily: (Boolean) -> Unit,
    editProfile: () -> Unit,
) {
    val chats by container.db.contacts().observeChatSummaries().collectAsStateWithLifecycle(emptyList())
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        Header("Messages", deviceCount) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconSquareButton(FamIcons.Scan, "Scan QR code", onClick = { addFamily(true) })
                IconSquareButton(FamIcons.Settings, "Edit profile", onClick = editProfile)
            }
        }
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth().fadingScrollbar(list),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (chats.isEmpty()) {
                item { EmptyFamily() }
            }
            items(chats, key = { it.contact.uid }) { ChatRow(it, onClick = { openChat(it.contact.uid) }) }
            item {
                FamilyOnlyNote("Only family you've scanned in person can reach you.", Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun EmptyFamily() {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Fam.Surface)
            .border(1.dp, Fam.BorderStrong, RoundedCornerShape(20.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("No family yet", style = FamType.Heading)
        Text(
            "Tap Add family, then scan each other's QR codes while you're together. " +
                "Both of you need to scan so you can message each other.",
            style = FamType.Small,
        )
    }
}

@Composable
private fun ChatRow(chat: ChatSummary, onClick: () -> Unit) {
    val c = chat.contact
    val unread = chat.unread > 0
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (unread) Fam.Surface else Color.Transparent)
            .border(1.dp, if (unread) Fam.BorderStrong else Color.Transparent, shape)
            .clickable(role = Role.Button, onClickLabel = "Open chat with ${c.displayName}", onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        FamAvatar(c.displayName, Avatar.decode(c.avatar), size = 52.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.displayName, style = FamType.BodyStrong, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                chat.lastAt?.let { MonoText(formatListTime(it), color = if (unread) Fam.Accent else Fam.TextMuted) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val preview = when {
                    chat.lastBody == null -> "Say hi"
                    chat.lastFromMe == true -> "You: ${chat.lastBody}"
                    else -> chat.lastBody
                }
                Text(
                    preview,
                    style = FamType.Body.copy(fontSize = 14.sp, color = if (unread) Fam.TextSoft else Fam.TextMuted),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (unread) {
                    Box(
                        Modifier
                            .heightIn(min = 22.dp)
                            .widthIn(min = 22.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Fam.Accent)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (chat.unread > 99) "99+" else chat.unread.toString(),
                            style = FamType.Button.copy(fontSize = 12.sp, color = Fam.OnAccent),
                        )
                    }
                }
            }
        }
    }
}

// ---------------- Family ----------------

@Composable
private fun FamilyTab(container: AppContainer, openContact: (String) -> Unit) {
    val contacts by container.db.contacts().observeAll().collectAsStateWithLifecycle(emptyList())
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MonoText("FAMLINK", color = Fam.Accent, style = FamType.MonoLabel, modifier = Modifier.heightIn(min = 44.dp).padding(top = 14.dp))
            Text("Family", style = FamType.Display)
            Text("Tap someone to check their safety number.", style = FamType.Small)
        }
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth().fadingScrollbar(list),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (contacts.isEmpty()) item { EmptyFamily() }
            items(contacts, key = { it.uid }) { c -> FamilyRow(c) { openContact(c.uid) } }
        }
    }
}

@Composable
private fun FamilyRow(c: ContactEntity, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Fam.Surface)
            .border(1.dp, Fam.Border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        FamAvatar(c.displayName, Avatar.decode(c.avatar), size = 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(c.displayName, style = FamType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MonoText(
                if (c.verified) "VERIFIED" else "NOT VERIFIED · COMPARE SAFETY NUMBER",
                color = if (c.verified) Fam.Accent else Fam.Amber,
            )
        }
        Icon(if (c.verified) FamIcons.ShieldCheck else FamIcons.Shield, null, tint = if (c.verified) Fam.SecureText else Fam.Amber, modifier = Modifier.size(22.dp))
    }
}

// ---------------- Security ----------------

@Composable
private fun SecurityTab(container: AppContainer, deviceCount: Int) {
    val scroll = rememberScrollState()
    val fingerprint = remember { runCatching { SafetyNumber.forKey(container.keys.publicKey) }.getOrNull() }
    Column(
        Modifier
            .fillMaxSize()
            .fadingScrollbar(scroll)
            .verticalScroll(scroll)
    ) {
        Header("Security", deviceCount)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoCard(FamIcons.Key, "This device's key",
                "Your private key was made on this device and is locked by the Android Keystore. It never leaves the device, not even to our server.") {
                fingerprint?.let {
                    Spacer(Modifier.height(4.dp))
                    MonoText("KEY FINGERPRINT")
                    Text(it.joinToString(" "), style = FamType.Mono.copy(fontSize = 15.sp, color = Fam.Text, letterSpacing = 0.08.sp))
                }
            }
            InfoCard(FamIcons.Lock, "End-to-end encrypted",
                "Messages are locked on your device with your family member's public key. The server only ever stores scrambled bytes it can't read, and deletes them once delivered.")
            InfoCard(FamIcons.Shield, "Family only",
                "Nobody can search for you. Someone can only message you after you've added them, by scanning their code or entering a pairing code.")
            InfoCard(FamIcons.ShieldCheck, "Safety numbers",
                "Open someone on the Family tab and compare the 30 digits with theirs. If they match, nobody is in the middle.")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun InfoCard(icon: ImageVector, title: String, body: String, extra: @Composable () -> Unit = {}) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Fam.Surface)
            .border(1.dp, Fam.Border, shape)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(Fam.SecureBg).border(1.dp, Fam.SecureBorder, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Fam.SecureText, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = FamType.BodyStrong)
            Text(body, style = FamType.Small)
            extra()
        }
    }
}

// ---------------- Chrome ----------------

@Composable
private fun AddFamilyFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .shadow(16.dp, shape, ambientColor = Fam.Accent, spotColor = Fam.Accent)
            .height(56.dp)
            .clip(shape)
            .background(Fam.Accent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(FamIcons.Plus, null, tint = Fam.OnAccent, modifier = Modifier.size(22.dp))
        Text("Add family", style = FamType.Button.copy(color = Fam.OnAccent))
    }
}

@Composable
private fun BottomNav(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Fam.Bars)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Fam.Divider))
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Tab.entries.forEachIndexed { i, t ->
                val on = i == selected
                val color = if (on) Fam.Accent else Fam.TextMuted
                Column(
                    Modifier
                        .widthIn(min = 72.dp)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Tab, onClickLabel = t.label) { onSelect(i) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(t.icon, null, tint = color, modifier = Modifier.size(22.dp))
                    Text(t.label, style = FamType.Button.copy(fontSize = 11.sp, color = color, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium))
                }
            }
        }
    }
}
