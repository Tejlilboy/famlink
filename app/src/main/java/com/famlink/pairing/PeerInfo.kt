package com.famlink.pairing

import com.famlink.crypto.KeyManager
import com.famlink.crypto.Sodium
import com.famlink.data.Avatar
import com.famlink.data.ProfileStore
import org.json.JSONObject

/** What two devices exchange when pairing: who they are and their public key. */
data class PeerInfo(
    val uid: String,
    val publicKey: ByteArray,
    val name: String,
    val avatar: Avatar,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("uid", uid)
        .put("pk", KeyManager.b64(publicKey))
        .put("name", name)
        .put("av", avatar.encode())

    /** The text inside the QR code. */
    fun toQrText(): String = toJson().put("t", QR_TYPE).put("v", 1).toString()

    override fun equals(other: Any?) = other is PeerInfo && other.uid == uid && other.publicKey.contentEquals(publicKey)
    override fun hashCode() = uid.hashCode()

    companion object {
        private const val QR_TYPE = "famlink"
        private val UID_RE = Regex("^[A-Za-z0-9]{1,128}$")

        fun fromQrText(text: String): PeerInfo? = runCatching {
            val o = JSONObject(text)
            if (o.optString("t") != QR_TYPE || o.optInt("v") != 1) return null
            fromJson(o)
        }.getOrNull()

        /** Validates everything: this data came from another device or from Firestore. */
        fun fromJson(o: JSONObject?): PeerInfo? = runCatching {
            if (o == null) return null
            val uid = o.getString("uid")
            val pk = KeyManager.unb64(o.getString("pk"))
            val name = o.getString("name").trim().take(ProfileStore.MAX_NAME)
            if (!UID_RE.matches(uid) || pk.size != Sodium.PUBLIC_KEY_BYTES || name.isEmpty()) return null
            PeerInfo(uid, pk, name, Avatar.decode(o.optString("av")))
        }.getOrNull()

        fun fromMap(m: Map<*, *>?): PeerInfo? {
            if (m == null) return null
            return fromJson(JSONObject().apply {
                put("uid", m["uid"]); put("pk", m["pk"]); put("name", m["name"]); put("av", m["av"])
            })
        }
    }
}
