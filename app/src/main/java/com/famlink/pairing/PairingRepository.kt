package com.famlink.pairing

import android.util.Log
import com.famlink.auth.AuthManager
import com.famlink.chat.Photos
import com.famlink.crypto.KeyManager
import com.famlink.crypto.Sodium
import com.famlink.data.AppDatabase
import com.famlink.data.ContactEntity
import com.famlink.data.ProfileStore
import com.famlink.data.Remote
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/**
 * Pairing = learning a family member's uid + public key, and telling Firestore
 * "this uid may write to my inbox".
 *
 * Two ways to pair:
 *  1. QR (preferred): scan their code in person. Nothing goes via the server, so the key can't
 *     be swapped by a man-in-the-middle. Contact is saved as verified.
 *  2. Pairing code (FAM-XXXX-XXXX): their info goes through a short-lived Firestore doc.
 *     Because the server relays it, you should compare safety numbers afterwards.
 */
class PairingRepository(
    private val db: AppDatabase,
    private val auth: AuthManager,
    private val keys: KeyManager,
    private val profile: ProfileStore,
    private val photos: Photos,
) {
    fun me(): PeerInfo {
        val p = profile.profile.value ?: error("No profile yet")
        return PeerInfo(auth.uid ?: error("Not signed in"), keys.publicKey, p.displayName, p.avatar)
    }

    /**
     * Saves the contact locally and adds them to my trusted list in Firestore, which is what
     * allows them to write to my inbox (enforced by security rules).
     */
    suspend fun addContact(peer: PeerInfo, verified: Boolean) {
        val me = auth.uid ?: error("Not signed in")
        require(peer.uid != me) { "That's your own code" }
        val existing = db.contacts().get(peer.uid)
        db.contacts().upsert(
            ContactEntity(
                uid = peer.uid,
                displayName = peer.name,
                avatar = peer.avatar.encode(),
                publicKey = KeyManager.b64(peer.publicKey),
                // A key change un-verifies; a re-scan in person verifies.
                verified = verified || (existing?.verified == true && existing.publicKey == KeyManager.b64(peer.publicKey)),
                addedAt = existing?.addedAt ?: System.currentTimeMillis(),
            )
        )
        // 1 write. Firestore queues it if offline and sends it later.
        Remote.trustedDoc(me, peer.uid).set(mapOf("addedAt" to FieldValue.serverTimestamp()))
            .addOnFailureListener { Log.w(TAG, "trust write failed: ${it.javaClass.simpleName}") }
    }

    suspend fun removeContact(uid: String) {
        val me = auth.uid ?: return
        Remote.trustedDoc(me, uid).delete()
        db.messages().mediaPathsFor(uid).forEach(photos::delete)
        db.messages().deleteConversation(uid)
        db.contacts().delete(uid)
    }

    // ---------- Pairing codes ----------

    /** Creates FAM-XXXX-XXXX in Firestore. 1 write. Valid for 5 minutes (enforced by rules). */
    suspend fun createCode(): String {
        val me = me()
        val code = newCode()
        Remote.pairingDoc(code).set(
            mapOf(
                "uid" to me.uid,
                "pk" to KeyManager.b64(me.publicKey),
                "name" to me.name,
                "av" to me.avatar.encode(),
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        return code
    }

    /** Waits for the other person to enter my code. 1 read now + 1 when they respond. */
    fun listenForResponse(code: String, onResponse: (PeerInfo) -> Unit): ListenerRegistration =
        Remote.pairingDoc(code).addSnapshotListener { snap, err ->
            if (err != null || snap == null || !snap.exists()) return@addSnapshotListener
            PeerInfo.fromMap(snap.get("resp") as? Map<*, *>)?.let(onResponse)
        }

    fun deleteCode(code: String) {
        Remote.pairingDoc(code).delete()
    }

    /** I typed someone's code: fetch their info (1 read, straight from the server). */
    suspend fun redeemCode(input: String): PeerInfo? {
        val code = normalizeCode(input) ?: return null
        val snap = runCatching { Remote.pairingDoc(code).get(Source.SERVER).await() }.getOrNull()
        if (snap == null || !snap.exists()) return null
        return PeerInfo.fromMap(snap.data)
    }

    /** Sends my info back through the code doc so they can add me too. 1 write. */
    suspend fun respondToCode(input: String) {
        val code = normalizeCode(input) ?: error("Bad code")
        val me = me()
        Remote.pairingDoc(code).update(
            "resp",
            mapOf("uid" to me.uid, "pk" to KeyManager.b64(me.publicKey), "name" to me.name, "av" to me.avatar.encode()),
        ).await()
    }

    companion object {
        private const val TAG = "Pairing"

        // 32 symbols: no 0/O or 1/I, which are easy to mix up when reading aloud.
        private const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        const val CODE_TTL_MS = 5 * 60 * 1000L

        /** 8 random symbols x 5 bits = 40 bits: far too many to guess within 5 minutes. */
        private fun newCode(): String {
            val bytes = Sodium.randomBytes(8)
            val s = bytes.joinToString("") { ALPHABET[it.toInt() and 31].toString() }
            return "FAM-${s.substring(0, 4)}-${s.substring(4)}"
        }

        /** Accepts "fam 7k2q 9xwd", "7K2Q9XWD", "FAM-7K2Q-9XWD"... */
        fun normalizeCode(input: String): String? {
            var s = input.uppercase().filter { it.isLetterOrDigit() }
            if (s.length == 11 && s.startsWith("FAM")) s = s.substring(3)
            if (s.length != 8 || s.any { it !in ALPHABET }) return null
            return "FAM-${s.substring(0, 4)}-${s.substring(4)}"
        }
    }
}
