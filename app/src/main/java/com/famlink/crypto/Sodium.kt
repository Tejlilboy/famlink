package com.famlink.crypto

import com.goterl.lazysodium.LazySodiumAndroid
import com.goterl.lazysodium.SodiumAndroid

/**
 * One shared libsodium instance. Loading the native library is slow-ish, so do it once.
 *
 * We only ever call well-known libsodium primitives through it:
 *  - crypto_box_keypair   -> X25519 key pair
 *  - crypto_box_easy      -> encrypt + authenticate (X25519 + XSalsa20-Poly1305)
 *  - crypto_generichash   -> BLAKE2b hash (for safety numbers)
 *  - randombytes_buf      -> secure random bytes (nonces, pairing codes)
 */
object Sodium {
    val ls: LazySodiumAndroid by lazy { LazySodiumAndroid(SodiumAndroid()) }

    const val PUBLIC_KEY_BYTES = 32   // crypto_box_PUBLICKEYBYTES
    const val SECRET_KEY_BYTES = 32   // crypto_box_SECRETKEYBYTES
    const val NONCE_BYTES = 24        // crypto_box_NONCEBYTES
    const val MAC_BYTES = 16          // crypto_box_MACBYTES

    fun randomBytes(n: Int): ByteArray = ls.randomBytesBuf(n)
}
