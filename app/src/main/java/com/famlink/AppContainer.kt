package com.famlink

import android.content.Context
import com.famlink.auth.AuthManager
import com.famlink.chat.ChatRepository
import com.famlink.chat.Photos
import com.famlink.chat.InboxSync
import com.famlink.crypto.KeyManager
import com.famlink.crypto.MessageCrypto
import com.famlink.data.AppDatabase
import com.famlink.data.Profile
import com.famlink.data.ProfileStore
import com.famlink.pairing.PairingRepository
import com.famlink.push.PushSender
import com.famlink.push.PushTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Creates every long-lived object once and hands them out ("manual dependency injection").
 * No framework, so you can read exactly what depends on what.
 */
class AppContainer(context: Context) {
    /** Lives as long as the app process; for work that must finish even if a screen closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val db = AppDatabase.create(context)
    val keys = KeyManager(context)
    val crypto = MessageCrypto(keys)
    val profile = ProfileStore(context)
    val auth = AuthManager()
    val push = PushSender(auth, scope)
    val pushTokens = PushTokens(auth, profile)
    val photos = Photos(context)
    val chat = ChatRepository(db, auth, crypto, push, photos, scope)
    val pairing = PairingRepository(db, auth, keys, profile, photos)
    val inboxSync = InboxSync(auth, keys, chat, scope)

    val isOnboarded: Boolean
        get() = profile.profile.value != null && keys.hasKeys && auth.uid != null

    /** Called once when the process starts. */
    fun onAppStart() {
        if (!isOnboarded) return
        scope.launch { runCatching { pushTokens.sync() } }
        scope.launch { runCatching { chat.resumePending() } }
        scope.launch { runCatching { chat.retryMediaDownloads() } }
    }

    /** First-launch setup: anonymous sign-in, key generation, profile. Needs internet once. */
    suspend fun completeOnboarding(p: Profile) {
        auth.ensureSignedIn()
        keys.ensureKeys()
        profile.save(p)
        kotlinx.coroutines.withContext(Dispatchers.Main) { inboxSync.start() }
        scope.launch { runCatching { pushTokens.sync() } }
    }
}
