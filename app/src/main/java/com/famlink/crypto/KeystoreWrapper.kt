package com.famlink.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Protects our libsodium private key at rest using the Android Keystore.
 *
 * Why not put the X25519 key itself in the Keystore? The Keystore can't do libsodium's
 * crypto_box, so the X25519 key has to exist in app memory to be used. What we *can* do is:
 *   1. Ask the Keystore to create an AES-256 key that never leaves secure hardware
 *      (TEE / StrongBox on most phones). The app can use it but can never read it.
 *   2. Encrypt ("wrap") the X25519 private key with that AES key (AES-GCM, done by the OS).
 *   3. Store only the wrapped bytes on disk.
 * Someone copying the app's files off the device gets useless ciphertext.
 */
object KeystoreWrapper {
    private const val ALIAS = "famlink_identity_wrap_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    /** Returns IV (12 bytes) followed by AES-GCM ciphertext+tag. */
    fun wrap(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey()) // Keystore picks a fresh random IV
        return cipher.iv + cipher.doFinal(plain)
    }

    fun unwrap(blob: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = blob.copyOfRange(0, IV_BYTES)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
    }
}
