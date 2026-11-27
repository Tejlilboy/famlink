package com.famlink.push

import android.util.Log
import com.famlink.FamLinkApp
import com.famlink.data.MessageEntity
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives the content-free "you have mail" push sent by the Worker.
 * Android gives us a few seconds of background time here: fetch, decrypt, store, notify.
 */
class FamLinkMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val app = applicationContext as FamLinkApp
        val c = app.container
        // App is open and the realtime listener is already handling it: skip the extra read.
        if (c.inboxSync.isListening) return

        // onMessageReceived runs on a background thread, so blocking briefly is fine.
        val fresh = runBlocking {
            withTimeoutOrNull(15_000) { runCatching { c.chat.fetchPendingOnce() }.getOrNull() }
        }.orEmpty()

        fresh.groupBy { it.contactUid }.forEach { (uid, msgs) ->
            val name = runBlocking { c.db.contacts().get(uid)?.displayName } ?: return@forEach
            val kinds = msgs.map { it.kind }.distinct()
            val what = when (kinds.singleOrNull()) {
                MessageEntity.PHOTO -> "photo"
                MessageEntity.VOICE -> "voice message"
                MessageEntity.LOCATION -> "location"
                else -> "message"
            }
            Notifications.showNewMessage(app, uid, name, msgs.size, what)
        }
        if (fresh.isEmpty()) Log.d(TAG, "push received, nothing new")
    }

    // FCM 26 deprecates onNewToken in favour of onRegistered. Both upload the token;
    // PushTokens.sync() skips the write if it hasn't changed, so handling both costs nothing.
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) = uploadToken(token)

    override fun onRegistered(token: String) = uploadToken(token)

    private fun uploadToken(token: String) {
        val c = (applicationContext as FamLinkApp).container
        c.scope.launch { runCatching { c.pushTokens.sync(token) } }
    }

    companion object { private const val TAG = "FamLinkPush" }
}
