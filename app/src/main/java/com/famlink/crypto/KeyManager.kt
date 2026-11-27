package com.famlink.crypto

import android.content.Context
import androidx.core.content.edit
import android.util.Base64

/**
 * This device's identity key pair (X25519).
 *
 *  - Public key: shared with family in the QR code. Safe for anyone to see.
 *  - Private key: never leaves the device. Stored wrapped by [KeystoreWrapper].
 *
 * Losing the private key (e.g. uninstalling the app) means re-pairing with everyone.
 * Backup/restore is a Phase 4 item.
 */
class KeyManager(context: Context) {
    private val prefs = context.getSharedPreferences("identity", Context.MODE_PRIVATE)

    @Volatile private var cachedSecret: ByteArray? = null

    val hasKeys: Boolean get() = prefs.contains(KEY_PUBLIC) && prefs.contains(KEY_SECRET_WRAPPED)

    /** Generates the key pair once (first launch). Safe to call repeatedly. */
    @Synchronized
    fun ensureKeys() {
        if (hasKeys) return
        val pk = ByteArray(Sodium.PUBLIC_KEY_BYTES)
        val sk = ByteArray(Sodium.SECRET_KEY_BYTES)
        check(Sodium.ls.cryptoBoxKeypair(pk, sk)) { "crypto_box_keypair failed" }
        prefs.edit {
            putString(KEY_PUBLIC, b64(pk))
            putString(KEY_SECRET_WRAPPED, b64(KeystoreWrapper.wrap(sk)))
        }
        cachedSecret = sk
    }

    val publicKey: ByteArray
        get() = unb64(prefs.getString(KEY_PUBLIC, null) ?: error("No identity key yet"))

    /** Unwrapped on first use, then kept in memory while the app runs. */
    internal val secretKey: ByteArray
        @Synchronized get() {
            cachedSecret?.let { return it }
            val wrapped = prefs.getString(KEY_SECRET_WRAPPED, null) ?: error("No identity key yet")
            return KeystoreWrapper.unwrap(unb64(wrapped)).also { cachedSecret = it }
        }

    companion object {
        private const val KEY_PUBLIC = "pk"
        private const val KEY_SECRET_WRAPPED = "sk_wrapped"

        fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
        fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)
    }
}
