package com.famlink.push

import com.famlink.auth.AuthManager
import com.famlink.data.ProfileStore
import com.famlink.data.Remote
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

/**
 * Stores this device's FCM token at users/{uid}.fcmToken so the Worker knows where to send pushes.
 * Only writes when the token actually changed (it rarely does), so normally costs nothing.
 */
class PushTokens(private val auth: AuthManager, private val profile: ProfileStore) {
    suspend fun sync(newToken: String? = null) {
        val me = auth.uid ?: return
        // Deprecated in FCM 26 but still the only call that returns the token directly.
        @Suppress("DEPRECATION")
        val token = newToken ?: FirebaseMessaging.getInstance().token.await()
        if (token == profile.uploadedPushToken) return
        Remote.userDoc(me).set(mapOf("fcmToken" to token)).await()
        profile.uploadedPushToken = token
    }
}
