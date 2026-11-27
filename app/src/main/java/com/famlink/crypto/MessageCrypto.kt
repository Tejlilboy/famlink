package com.famlink.crypto

/**
 * Encrypts and decrypts message payloads with libsodium's crypto_box.
 *
 * crypto_box = X25519 key agreement + XSalsa20 stream cipher + Poly1305 MAC.
 *  - Only the recipient (their private key) can decrypt.
 *  - The MAC proves the message came from the holder of the sender's private key and
 *    wasn't changed in transit. Firestore can't forge or edit a message.
 *  - Every message gets a fresh random 24-byte nonce. 24 bytes is large enough that random
 *    nonces never repeat in practice, which is why XSalsa20 was chosen for crypto_box.
 */
class MessageCrypto(private val keys: KeyManager) {

    class Sealed(val nonce: ByteArray, val ciphertext: ByteArray)

    fun encrypt(plaintext: ByteArray, recipientPublicKey: ByteArray): Sealed {
        val nonce = Sodium.randomBytes(Sodium.NONCE_BYTES)
        val out = ByteArray(plaintext.size + Sodium.MAC_BYTES)
        val ok = Sodium.ls.cryptoBoxEasy(
            out, plaintext, plaintext.size.toLong(), nonce, recipientPublicKey, keys.secretKey,
        )
        check(ok) { "crypto_box_easy failed" }
        return Sealed(nonce, out)
    }

    /** Returns null if the message was tampered with or wasn't from [senderPublicKey]. */
    fun decrypt(ciphertext: ByteArray, nonce: ByteArray, senderPublicKey: ByteArray): ByteArray? {
        if (nonce.size != Sodium.NONCE_BYTES || ciphertext.size < Sodium.MAC_BYTES) return null
        val out = ByteArray(ciphertext.size - Sodium.MAC_BYTES)
        val ok = Sodium.ls.cryptoBoxOpenEasy(
            out, ciphertext, ciphertext.size.toLong(), nonce, senderPublicKey, keys.secretKey,
        )
        return if (ok) out else null
    }
}
