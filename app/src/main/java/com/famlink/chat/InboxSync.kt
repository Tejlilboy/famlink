package com.famlink.chat

import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.famlink.auth.AuthManager
import com.famlink.crypto.KeyManager
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Exactly ONE realtime listener: on my own inbox, and only while the app is on screen.
 *
 * - Attached when the app comes to the foreground, detached when it goes to the background.
 *   In the background, FCM wakes us instead, so no socket stays open draining battery.
 * - Because delivered messages are deleted from Firestore, the inbox only ever holds
 *   *undelivered* messages. Attaching the listener never re-downloads old chat history.
 */
class InboxSync(
    private val auth: AuthManager,
    private val keys: KeyManager,
    private val chat: ChatRepository,
    private val scope: CoroutineScope,
) : DefaultLifecycleObserver {

    private var registration: ListenerRegistration? = null
    private var inForeground = false

    /** True while the listener is live; the push service skips its own fetch then. */
    @Volatile var isListening = false
        private set

    override fun onStart(owner: LifecycleOwner) { inForeground = true; start() }
    override fun onStop(owner: LifecycleOwner) { inForeground = false; stop() }

    fun start() {
        if (registration != null || !inForeground) return
        val me = auth.uid ?: return
        if (!keys.hasKeys) return
        registration = chat.inboxQuery(me).addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w("InboxSync", "listener error: ${err.code}")
                return@addSnapshotListener
            }
            // Only ADDED docs. Our own deletes show up as REMOVED and are ignored.
            val added = snap?.documentChanges.orEmpty()
                .filter { it.type == DocumentChange.Type.ADDED }
                .map { it.document }
            if (added.isNotEmpty()) scope.launch { chat.process(added) }
        }
        isListening = true
    }

    fun stop() {
        registration?.remove()
        registration = null
        isListening = false
    }
}
