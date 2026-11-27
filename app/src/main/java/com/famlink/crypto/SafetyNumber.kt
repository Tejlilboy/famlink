package com.famlink.crypto

/**
 * Safety numbers let two people check, by reading digits aloud, that they really have each
 * other's keys and not keys swapped in by someone in the middle (e.g. a compromised server).
 *
 * Both phones compute: BLAKE2b( label || smaller_key || larger_key )
 * Sorting the keys means both sides hash the same bytes and get the same digits.
 * The hash is only *displayed* as digits: 6 groups of 5 digits, each from 5 hash bytes.
 */
object SafetyNumber {
    private val LABEL = "FamLink-safety-number-v1".toByteArray()

    fun forPair(keyA: ByteArray, keyB: ByteArray): List<String> {
        val (first, second) = if (compare(keyA, keyB) <= 0) keyA to keyB else keyB to keyA
        return digits(hash(LABEL + first + second))
    }

    /** A fingerprint of just one key (shown on the Security tab). */
    fun forKey(key: ByteArray): List<String> = digits(hash(LABEL + key))

    private fun hash(input: ByteArray): ByteArray {
        val out = ByteArray(32)
        check(Sodium.ls.cryptoGenericHash(out, out.size, input, input.size.toLong(), null, 0)) {
            "crypto_generichash failed"
        }
        return out
    }

    private fun digits(h: ByteArray): List<String> = (0 until 6).map { group ->
        var n = 0L
        for (i in 0 until 5) n = (n shl 8) or (h[group * 5 + i].toLong() and 0xFF)
        (n % 100_000).toString().padStart(5, '0')
    }

    private fun compare(a: ByteArray, b: ByteArray): Int {
        for (i in 0 until minOf(a.size, b.size)) {
            val d = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
            if (d != 0) return d
        }
        return a.size - b.size
    }
}
