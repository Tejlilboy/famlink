package com.famlink.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Profile(val displayName: String, val avatar: Avatar)

/** My own name/avatar, plus small bits of local bookkeeping. */
class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("profile", Context.MODE_PRIVATE)

    private val _profile = MutableStateFlow(load())
    val profile: StateFlow<Profile?> = _profile.asStateFlow()

    private fun load(): Profile? {
        val name = prefs.getString("name", null) ?: return null
        return Profile(name, Avatar.decode(prefs.getString("avatar", null)))
    }

    fun save(profile: Profile) {
        prefs.edit {
            putString("name", profile.displayName)
            putString("avatar", profile.avatar.encode())
        }
        _profile.value = profile
    }

    /** The FCM token we last uploaded, so we only write to Firestore when it changes. */
    var uploadedPushToken: String?
        get() = prefs.getString("uploaded_push_token", null)
        set(v) { prefs.edit { putString("uploaded_push_token", v) } }

    companion object {
        const val MAX_NAME = 24
    }
}
