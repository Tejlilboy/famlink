package com.famlink.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.famlink.AppContainer
import com.famlink.crypto.KeyManager
import com.famlink.crypto.SafetyNumber
import com.famlink.data.Avatar
import com.famlink.ui.components.FamAvatar
import com.famlink.ui.components.FamIcons
import com.famlink.ui.components.IconSquareButton
import com.famlink.ui.components.MonoText
import com.famlink.ui.components.PrimaryButton
import com.famlink.ui.components.SecondaryButton
import com.famlink.ui.components.SecureBadge
import com.famlink.ui.components.fadingScrollbar
import com.famlink.ui.theme.Fam
import com.famlink.ui.theme.FamType
import kotlinx.coroutines.launch

/** A family member's details: safety number, verify, remove. */
@Composable
fun ContactScreen(container: AppContainer, uid: String, onBack: () -> Unit, onRemoved: () -> Unit) {
    val contact by remember(uid) { container.db.contacts().observe(uid) }.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    var confirmRemove by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    Column(Modifier.fillMaxSize().background(Fam.Background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconSquareButton(FamIcons.Back, "Back", onBack, outlined = false)
            Text("Safety number", style = FamType.Title, modifier = Modifier.padding(start = 8.dp))
        }
        val c = contact ?: return@Column
        val number = remember(c.publicKey) { SafetyNumber.forPair(container.keys.publicKey, KeyManager.unb64(c.publicKey)) }

        Column(
            Modifier.weight(1f).fadingScrollbar(scroll).verticalScroll(scroll).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            FamAvatar(c.displayName, Avatar.decode(c.avatar), size = 96.dp)
            Text(c.displayName, style = FamType.Display.copy(fontSize = 28.sp))
            if (c.verified) SecureBadge("VERIFIED", icon = FamIcons.ShieldCheck)
            else MonoText("NOT VERIFIED YET", color = Fam.Amber)
            SafetyNumberCard(number)
            Text(
                "Open ${c.displayName}'s FamLink → Family → your name. If both screens show the same 30 digits, " +
                    "your messages can only be read by the two of you.",
                style = FamType.Small.copy(fontSize = 14.sp), textAlign = TextAlign.Center,
            )
            if (!c.verified) {
                PrimaryButton(
                    "The numbers match", { scope.launch { container.db.contacts().markVerified(uid) } },
                    icon = FamIcons.ShieldCheck, modifier = Modifier.fillMaxWidth(), height = 56.dp,
                )
            }
            SecondaryButton(
                "Remove from family", { confirmRemove = true },
                icon = FamIcons.Trash, contentColor = Fam.Danger, modifier = Modifier.fillMaxWidth(),
            )
        }

        if (confirmRemove) {
            AlertDialog(
                onDismissRequest = { confirmRemove = false },
                containerColor = Fam.Surface,
                title = { Text("Remove ${c.displayName}?", style = FamType.Heading) },
                text = { Text("They won't be able to message you, and your chat history with them is deleted from this device.", style = FamType.Body.copy(color = Fam.TextMuted)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmRemove = false
                        scope.launch { container.pairing.removeContact(uid); onRemoved() }
                    }) { Text("Remove", style = FamType.Button.copy(color = Fam.Danger)) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmRemove = false }) { Text("Cancel", style = FamType.Button.copy(color = Fam.Text)) }
                },
            )
        }
    }
}
