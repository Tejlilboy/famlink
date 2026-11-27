package com.famlink.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Every Firestore location the app touches, in one place. (Matches firebase/firestore.rules.)
 *
 *   users/{uid}                      { fcmToken }             only the owner can read/write
 *   users/{uid}/trusted/{otherUid}   { addedAt }              "otherUid may message me"
 *   inboxes/{uid}/messages/{msgId}   { from, n, c, sentAt }   encrypted, deleted once delivered
 *   inboxes/{uid}/media/{msgId}      { from, n, c(bytes), sentAt }  encrypted photo/voice, same lifecycle
 *   pairing/{FAM-XXXX-XXXX}          { uid, pk, name, av, createdAt, resp? }   lives <= 5 min
 *
 * There is no collection you can query to "find" users. You need someone's uid, and the only
 * way to get it is from their QR code or a short-lived pairing code.
 */
object Remote {
    val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    fun userDoc(uid: String): DocumentReference = db.collection("users").document(uid)

    fun trustedDoc(owner: String, contact: String): DocumentReference =
        userDoc(owner).collection("trusted").document(contact)

    fun inbox(uid: String): CollectionReference =
        db.collection("inboxes").document(uid).collection("messages")

    /** Encrypted photos / voice notes, one per document, referenced by a message with the same id. */
    fun media(uid: String): CollectionReference =
        db.collection("inboxes").document(uid).collection("media")

    fun pairingDoc(code: String): DocumentReference = db.collection("pairing").document(code)

    /** Max undelivered messages fetched in one go. Every Firestore query has a limit. */
    const val INBOX_PAGE = 100L
}
