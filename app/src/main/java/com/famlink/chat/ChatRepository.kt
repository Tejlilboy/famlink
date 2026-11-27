package com.famlink.chat

import android.net.Uri
import android.util.Log
import com.famlink.auth.AuthManager
import com.famlink.crypto.KeyManager
import com.famlink.crypto.MessageCrypto
import com.famlink.data.AppDatabase
import com.famlink.data.ContactEntity
import com.famlink.data.MessageEntity
import com.famlink.data.Remote
import com.famlink.push.PushSender
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Sending and receiving everything that goes through an inbox.
 *
 * Every inbox document is one encrypted JSON payload. Its "t" (type) field says what it is:
 *   text | photo | voice | loc   -> shown as a bubble (stored in Room)
 *   receipt                      -> "delivered"/"read" ticks for messages I sent
 *   react                        -> a reaction on an existing bubble
 * Firestore can't tell these apart: they're all just ciphertext.
 *
 * Firestore cost (rough):
 *   text/location: 1 write (+1 rule read) + push (2 reads) + 1 read + 1 delete on receipt
 *   photo/voice:   the same, plus 1 media write (+1 rule read), 1 media read, 1 media delete
 *   receipt/react: 1 write (+1 rule read) + 1 read + 1 delete. NO push (they ride along later).
 */
class ChatRepository(
    private val db: AppDatabase,
    private val auth: AuthManager,
    private val crypto: MessageCrypto,
    private val push: PushSender,
    private val files: Photos,
    private val scope: CoroutineScope,
) {
    private val receiveLock = Mutex()
    private val downloadLock = Mutex()

    fun conversation(contactUid: String): Flow<List<MessageEntity>> =
        db.messages().observeConversation(contactUid, limit = 500)

    // ======================= Sending bubbles =======================

    private fun newMessage(contact: ContactEntity, kind: Int, body: String) = MessageEntity(
        id = UUID.randomUUID().toString(),
        contactUid = contact.uid,
        fromMe = true,
        body = body,
        sentAt = System.currentTimeMillis(),
        status = MessageEntity.SENDING,
        read = true,
        kind = kind,
    )

    suspend fun send(contact: ContactEntity, text: String) {
        val body = text.trim().take(MAX_BODY)
        if (body.isEmpty()) return
        sendBubble(contact, newMessage(contact, MessageEntity.TEXT, body))
    }

    /** Shrinks, stores locally, encrypts and sends a picked photo. Throws if it isn't a usable image. */
    suspend fun sendPhoto(contact: ContactEntity, uri: Uri) {
        val prepared = withContext(Dispatchers.IO) { files.prepare(uri) }
        val base = newMessage(contact, MessageEntity.PHOTO, PHOTO_LABEL)
        val path = withContext(Dispatchers.IO) { files.save(base.id, prepared.jpeg, "jpg") }
        sendBubble(contact, base.copy(mediaPath = path, thumb = prepared.thumb, width = prepared.width, height = prepared.height))
    }

    suspend fun sendVoice(contact: ContactEntity, recording: File, durationMs: Long) {
        val base = newMessage(contact, MessageEntity.VOICE, VOICE_LABEL)
        val path = withContext(Dispatchers.IO) {
            val bytes = recording.readBytes()
            recording.delete()
            require(bytes.size <= MAX_MEDIA_BYTES) { "Recording too large" }
            files.save(base.id, bytes, "m4a")
        }
        sendBubble(contact, base.copy(mediaPath = path, extra = JSONObject().put("dur", durationMs).toString()))
    }

    suspend fun sendLocation(contact: ContactEntity, location: SharedLocation) {
        sendBubble(contact, newMessage(contact, MessageEntity.LOCATION, LOCATION_LABEL).copy(extra = location.toJson()))
    }

    suspend fun retry(contact: ContactEntity, msg: MessageEntity) {
        if (!msg.fromMe || msg.status != MessageEntity.FAILED) return
        db.messages().setStatus(msg.id, MessageEntity.SENDING)
        upload(contact, msg)
    }

    private suspend fun sendBubble(contact: ContactEntity, msg: MessageEntity) {
        db.messages().insertIfNew(msg)
        upload(contact, msg)
    }

    private fun payloadFor(msg: MessageEntity): JSONObject {
        val p = JSONObject().put("v", 1)
        when (msg.kind) {
            MessageEntity.PHOTO -> {
                p.put("t", "photo").put("w", msg.width).put("h", msg.height)
                msg.thumb?.let { p.put("thumb", KeyManager.b64(it)) }
            }
            MessageEntity.VOICE -> p.put("t", "voice").put("dur", durationOf(msg))
            MessageEntity.LOCATION -> p.put("t", "loc").put("loc", JSONObject(msg.extra ?: "{}"))
            else -> p.put("t", "text").put("body", msg.body)
        }
        return p
    }

    private suspend fun upload(contact: ContactEntity, msg: MessageEntity) {
        val me = auth.uid ?: return
        val theirKey = KeyManager.unb64(contact.publicKey)
        val sealed = crypto.encrypt(payloadFor(msg).toString().toByteArray(Charsets.UTF_8), theirKey)

        // A batch is all-or-nothing: a photo/voice file and the message announcing it arrive together.
        val batch = Remote.db.batch()
        if (msg.kind == MessageEntity.PHOTO || msg.kind == MessageEntity.VOICE) {
            val path = msg.mediaPath ?: return
            val bytes = withContext(Dispatchers.IO) { File(path).readBytes() }
            val sealedFile = crypto.encrypt(bytes, theirKey)
            batch.set(
                Remote.media(contact.uid).document(msg.id),
                mapOf(
                    "from" to me,
                    "n" to KeyManager.b64(sealedFile.nonce),
                    "c" to Blob.fromBytes(sealedFile.ciphertext), // raw bytes, no base64 overhead
                    "sentAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
        batch.set(Remote.inbox(contact.uid).document(msg.id), inboxDoc(me, sealed))
        // commit() returns immediately; Firestore keeps the write queued (even across restarts)
        // until it reaches the server. We wait for that in the background.
        val task = batch.commit()
        scope.launch {
            try {
                task.await()
                db.messages().applyReceipt(contact.uid, listOf(msg.id), MessageEntity.SENT)
                push.notify(contact.uid)
            } catch (e: FirebaseFirestoreException) {
                // PERMISSION_DENIED here almost always means they haven't added us back yet.
                Log.w(TAG, "send failed: ${e.code}")
                db.messages().setStatus(msg.id, MessageEntity.FAILED)
            }
        }
    }

    private fun inboxDoc(me: String, sealed: MessageCrypto.Sealed) = mapOf(
        "from" to me,
        "n" to KeyManager.b64(sealed.nonce),
        "c" to KeyManager.b64(sealed.ciphertext),
        "sentAt" to FieldValue.serverTimestamp(),
    )

    /** Receipts and reactions: encrypted like everything else, but no Room bubble and no push. */
    private fun sendControl(contactUid: String, payload: JSONObject) {
        scope.launch {
            val me = auth.uid ?: return@launch
            val contact = db.contacts().get(contactUid) ?: return@launch
            val sealed = crypto.encrypt(payload.put("v", 1).toString().toByteArray(Charsets.UTF_8), KeyManager.unb64(contact.publicKey))
            Remote.inbox(contactUid).document(UUID.randomUUID().toString()).set(inboxDoc(me, sealed))
                .addOnFailureListener { Log.w(TAG, "control message failed") }
        }
    }

    /**
     * After a restart, messages may still be "SENDING" in Room. Their Firestore writes are still
     * queued in Firestore's local cache, so we just wait for the queue to drain.
     */
    suspend fun resumePending() {
        val pending = db.messages().pendingOutgoing()
        if (pending.isEmpty()) return
        runCatching { Remote.db.waitForPendingWrites().await() }.onFailure { return }
        pending.groupBy { it.contactUid }.forEach { (uid, msgs) ->
            db.messages().applyReceipt(uid, msgs.map { it.id }, MessageEntity.SENT)
            push.notify(uid)
        }
    }

    // ======================= Receipts & reactions =======================

    /** Opening a chat: mark everything read locally and tell the sender (one receipt per batch). */
    suspend fun markRead(contactUid: String) {
        val ids = db.messages().unreadIds(contactUid)
        if (ids.isEmpty()) return
        db.messages().markConversationRead(contactUid)
        sendReceipts(contactUid, ids, "read")
    }

    private fun sendReceipts(contactUid: String, ids: List<String>, state: String) {
        ids.chunked(RECEIPT_CHUNK).forEach { chunk ->
            sendControl(contactUid, JSONObject().put("t", "receipt").put("s", state).put("ids", JSONArray(chunk)))
        }
    }

    /** Sets (or clears, with null) my reaction on a bubble. */
    suspend fun react(msg: MessageEntity, reaction: String?) {
        val r = reaction?.takeIf { it in REACTIONS }
        db.messages().setMyReaction(msg.id, r)
        sendControl(msg.contactUid, JSONObject().put("t", "react").put("id", msg.id).put("r", r ?: ""))
    }

    // ======================= Receiving =======================

    fun inboxQuery(me: String): Query =
        Remote.inbox(me).orderBy("sentAt").limit(Remote.INBOX_PAGE)

    /**
     * One-shot fetch, used when a push wakes us up while the app is closed. 1 read.
     * (Even an empty result costs 1 read, so we only call this when a push says there's mail.)
     */
    suspend fun fetchPendingOnce(): List<MessageEntity> {
        val me = auth.uid ?: return emptyList()
        val snap = inboxQuery(me).get(Source.SERVER).await()
        return process(snap.documents)
    }

    /**
     * Decrypts incoming docs, applies them, then deletes them from Firestore (Firestore is a relay,
     * not storage). New bubbles get a "delivered" receipt and their media is downloaded.
     * Returns only new bubbles.
     */
    suspend fun process(docs: List<DocumentSnapshot>): List<MessageEntity> {
        val fresh = receiveLock.withLock {
            if (docs.isEmpty()) return emptyList()
            val fresh = mutableListOf<MessageEntity>()
            for (doc in docs) {
                when (val item = decode(doc)) {
                    is Incoming.Bubble -> if (db.messages().insertIfNew(item.msg) != -1L) fresh += item.msg
                    is Incoming.Receipt -> db.messages().applyReceipt(item.from, item.ids, item.status)
                    is Incoming.React -> db.messages().setTheirReaction(item.targetId, item.from, item.reaction)
                    null -> Unit
                }
            }
            // Delete everything we looked at, including junk we couldn't decrypt, in one batch.
            val batch = Remote.db.batch()
            docs.forEach { batch.delete(it.reference) }
            batch.commit().addOnFailureListener { Log.w(TAG, "delete batch failed") }
            fresh
        }
        fresh.groupBy { it.contactUid }.forEach { (uid, msgs) -> sendReceipts(uid, msgs.map { it.id }, "delivered") }
        fresh.filter { it.kind == MessageEntity.PHOTO || it.kind == MessageEntity.VOICE }.forEach { downloadMedia(it) }
        return fresh
    }

    /** Retries photos/voice notes that couldn't be downloaded earlier (e.g. we were offline). */
    suspend fun retryMediaDownloads() {
        db.messages().pendingMediaDownloads().forEach { downloadMedia(it) }
    }

    /** 1 read + 1 delete. Returns true if the file is now stored locally. */
    private suspend fun downloadMedia(msg: MessageEntity): Boolean = downloadLock.withLock {
        val current = db.messages().get(msg.id) ?: return false
        if (current.mediaPath != null) return current.mediaPath.isNotEmpty()
        val me = auth.uid ?: return false
        val contact = db.contacts().get(msg.contactUid) ?: return false
        val ref = Remote.media(me).document(msg.id)

        val snap = try {
            ref.get(Source.SERVER).await()
        } catch (e: Exception) {
            return false // offline or similar: leave it pending and retry later
        }
        if (!snap.exists() || snap.getString("from") != contact.uid) {
            db.messages().setMediaPath(msg.id, "") // gone for good: show "unavailable"
            if (snap.exists()) ref.delete()
            return false
        }
        val nonce = runCatching { KeyManager.unb64(snap.getString("n")!!) }.getOrNull()
        val cipher = snap.getBlob("c")?.toBytes()
        val plain = if (nonce != null && cipher != null) {
            crypto.decrypt(cipher, nonce, KeyManager.unb64(contact.publicKey))
        } else null
        if (plain == null) {
            Log.w(TAG, "dropping media that failed authentication")
            db.messages().setMediaPath(msg.id, "")
        } else {
            val ext = if (msg.kind == MessageEntity.VOICE) "m4a" else "jpg"
            val path = withContext(Dispatchers.IO) { files.save(msg.id, plain, ext) }
            db.messages().setMediaPath(msg.id, path)
        }
        ref.delete().addOnFailureListener { Log.w(TAG, "media delete failed") }
        plain != null
    }

    private sealed interface Incoming {
        class Bubble(val msg: MessageEntity) : Incoming
        class Receipt(val from: String, val ids: List<String>, val status: Int) : Incoming
        class React(val from: String, val targetId: String, val reaction: String?) : Incoming
    }

    private suspend fun decode(doc: DocumentSnapshot): Incoming? {
        val from = doc.getString("from") ?: return null
        val contact = db.contacts().get(from) ?: return null  // not family: drop it
        val nonce = runCatching { KeyManager.unb64(doc.getString("n")!!) }.getOrNull() ?: return null
        val cipher = runCatching { KeyManager.unb64(doc.getString("c")!!) }.getOrNull() ?: return null
        val plain = crypto.decrypt(cipher, nonce, KeyManager.unb64(contact.publicKey)) ?: run {
            Log.w(TAG, "dropping message that failed authentication")
            return null
        }
        val json = runCatching { JSONObject(String(plain, Charsets.UTF_8)) }.getOrNull() ?: return null
        val sentAt = doc.getTimestamp("sentAt")?.toDate()?.time ?: System.currentTimeMillis()
        val base = MessageEntity(
            id = doc.id,
            contactUid = from,
            fromMe = false,
            body = "",
            sentAt = sentAt,
            status = MessageEntity.RECEIVED,
            read = false,
        )
        val bubble: MessageEntity? = when (json.optString("t")) {
            "text" -> json.optString("body").take(MAX_BODY).takeIf { it.isNotBlank() }?.let { base.copy(body = it) }
            "photo" -> base.copy(
                body = PHOTO_LABEL,
                kind = MessageEntity.PHOTO,
                width = json.optInt("w").coerceIn(0, 10_000),
                height = json.optInt("h").coerceIn(0, 10_000),
                thumb = runCatching { KeyManager.unb64(json.getString("thumb")) }.getOrNull()
                    ?.takeIf { it.size <= 8 * 1024 },
            )
            "voice" -> base.copy(
                body = VOICE_LABEL,
                kind = MessageEntity.VOICE,
                extra = JSONObject().put("dur", json.optLong("dur").coerceIn(0, VoiceRecorder.MAX_MS + 5_000)).toString(),
            )
            "loc" -> SharedLocation.fromJson(json.optJSONObject("loc")?.toString())?.let {
                base.copy(body = LOCATION_LABEL, kind = MessageEntity.LOCATION, extra = it.toJson())
            }
            "receipt" -> {
                val status = when (json.optString("s")) {
                    "delivered" -> MessageEntity.DELIVERED
                    "read" -> MessageEntity.READ
                    else -> return null
                }
                val arr = json.optJSONArray("ids") ?: return null
                val ids = (0 until minOf(arr.length(), RECEIPT_CHUNK)).map { arr.optString(it) }.filter { it.length in 1..64 }
                return Incoming.Receipt(from, ids, status)
            }
            "react" -> {
                val target = json.optString("id").takeIf { it.length in 1..64 } ?: return null
                return Incoming.React(from, target, json.optString("r").takeIf { it in REACTIONS })
            }
            else -> null // a newer app version's message type; ignore it
        }
        return bubble?.let { Incoming.Bubble(it) }
    }

    companion object {
        private const val TAG = "Chat"
        const val MAX_BODY = 4000
        const val MAX_MEDIA_BYTES = 700 * 1024
        const val RECEIPT_CHUNK = 100
        const val PHOTO_LABEL = "Photo"
        const val VOICE_LABEL = "Voice message"
        const val LOCATION_LABEL = "Location"
        /** Reaction ids; drawn as stroke icons in the UI. */
        val REACTIONS = listOf("heart", "like", "haha", "star", "ok")

        fun durationOf(msg: MessageEntity): Long =
            runCatching { JSONObject(msg.extra!!).getLong("dur") }.getOrDefault(0L)
    }
}
