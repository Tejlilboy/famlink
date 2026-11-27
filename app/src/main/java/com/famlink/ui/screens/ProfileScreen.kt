package com.famlink.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.famlink.AppContainer
import com.famlink.data.Avatar
import com.famlink.data.Profile
import com.famlink.data.ProfileStore
import com.famlink.ui.components.FamAvatar
import com.famlink.ui.components.FamIcons
import com.famlink.ui.components.FamTextField
import com.famlink.ui.components.IconSquareButton
import com.famlink.ui.components.MonoText
import com.famlink.ui.components.PrimaryButton
import com.famlink.ui.components.fadingScrollbar
import com.famlink.ui.components.gridBackground
import com.famlink.ui.theme.Fam
import com.famlink.ui.theme.FamType
import kotlinx.coroutines.launch

/** First-run setup and later "edit profile". Kid-friendly: big avatar, big tap targets. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(container: AppContainer, firstRun: Boolean, onDone: () -> Unit) {
    val existing by container.profile.profile.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf(existing?.displayName.orEmpty()) }
    var avatar by remember { mutableStateOf(existing?.avatar ?: Avatar.DEFAULT) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    fun save() {
        val clean = name.trim().take(ProfileStore.MAX_NAME)
        if (clean.isEmpty()) { error = "Type your name first"; return }
        busy = true; error = null
        scope.launch {
            try {
                val p = Profile(clean, avatar)
                if (firstRun) container.completeOnboarding(p) else container.profile.save(p)
                onDone()
            } catch (e: Exception) {
                error = "Couldn't finish setup. Check the internet connection and try again."
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Fam.Background)
            .gridBackground()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            Modifier
                .weight(1f)
                .fadingScrollbar(scroll)
                .verticalScroll(scroll)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!firstRun) IconSquareButton(FamIcons.Back, "Back", onDone, outlined = false)
                MonoText(if (firstRun) "FAMLINK · SET UP THIS DEVICE" else "FAMLINK · YOUR PROFILE", color = Fam.Accent, style = FamType.MonoLabel)
            }
            Text(if (firstRun) "Welcome" else "Your profile", style = FamType.Display)
            Text(
                "Pick a name and a picture. Your family sees these when you add each other.",
                style = FamType.Body.copy(color = Fam.TextMuted),
            )

            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                FamAvatar(name.ifBlank { "?" }, avatar, size = 112.dp)
            }

            FamTextField(
                value = name,
                onValueChange = { name = it.take(ProfileStore.MAX_NAME) },
                placeholder = "Your name",
                modifier = Modifier.fillMaxWidth(),
                textStyle = FamType.Body.copy(fontSize = 18.sp),
                minHeight = 56.dp,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            )

            MonoText("COLOUR")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(Avatar.COLOR_COUNT) { i ->
                    val p = Fam.palette(i)
                    val on = avatar.color == i
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(p.fill)
                            .border(if (on) 3.dp else 1.5.dp, if (on) Fam.Text else p.ring, RoundedCornerShape(18.dp))
                            .clickable(role = Role.RadioButton, onClickLabel = "Colour ${i + 1}") { avatar = avatar.copy(color = i) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(20.dp).clip(RoundedCornerShape(7.dp)).background(p.ring))
                    }
                }
            }

            MonoText("PICTURE")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar.ICONS.forEach { id ->
                    val on = avatar.icon == id
                    val p = Fam.palette(avatar.color)
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (on) p.fill else Fam.Surface)
                            .border(if (on) 2.dp else 1.dp, if (on) p.ring else Fam.Border, RoundedCornerShape(18.dp))
                            .clickable(role = Role.RadioButton, onClickLabel = id.ifEmpty { "initials" }) { avatar = avatar.copy(icon = id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        val icon = FamIcons.avatarIcon(id)
                        val tint = if (on) p.text else Fam.TextSoft
                        if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
                        else Text(Avatar.initials(name.ifBlank { "Aa" }), style = FamType.Heading.copy(color = tint, fontSize = 18.sp))
                    }
                }
            }

            error?.let { Text(it, style = FamType.Small.copy(color = Fam.Danger)) }
            Spacer(Modifier.height(8.dp))
        }

        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
            PrimaryButton(
                text = when { busy -> "Setting up…"; firstRun -> "Continue"; else -> "Save" },
                onClick = ::save,
                enabled = !busy,
                icon = if (busy) null else FamIcons.Check,
                height = 56.dp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (firstRun) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(FamIcons.Lock, null, tint = Fam.TextMuted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.size(8.dp))
                Text("A private key is created now and never leaves this device", style = FamType.Small.copy(fontSize = 12.sp, color = Color(0xFF8C97A8)))
            }
        }
    }
}
