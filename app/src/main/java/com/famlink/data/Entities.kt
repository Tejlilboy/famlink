package com.famlink.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A trusted family member. Only people saved here can message us. */
@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey val uid: String,
    val displayName: String,
    val avatar: String,          // see [Avatar.encode]
    val publicKey: String,       // base64 X25519 public key
    val verified: Boolean,       // true = scanned in person or safety number compared
    val addedAt: Long,
)

/**
 * The local copy of every message. This database is the source of truth: Firestore only
 * holds a message until the recipient's phone has downloaded it.
 */
@Entity(
    tableName = "messages",
    indices = [Index(value = ["contactUid", "sentAt"])],
)
data class MessageEntity(
    @PrimaryKey val id: String,  // random UUID chosen by the sender; also the Firestore doc id
    val contactUid: String,
    val fromMe: Boolean,
    val body: String,            // the text, or "Photo" / "Voice message" / "Location" (chat list preview)
    val sentAt: Long,
    val status: Int,
    val read: Boolean,
    // ---- Added in DB version 2 ----
    @ColumnInfo(defaultValue = "0") val kind: Int = TEXT,
    /** Local file for photos/voice notes. null = not downloaded yet, "" = no longer available. */
    val mediaPath: String? = null,
    /** Tiny (~1 KB) JPEG preview shown blurred while a photo downloads. */
    val thumb: ByteArray? = null,
    @ColumnInfo(defaultValue = "0") val width: Int = 0,
    @ColumnInfo(defaultValue = "0") val height: Int = 0,
    /** Small JSON for kind-specific data: voice {"dur":ms}, location {"lat","lng","acc"}. */
    val extra: String? = null,
    /** Reactions in a 1:1 chat: one from me, one from them ("heart", "like", ...). */
    val myReaction: String? = null,
    val theirReaction: String? = null,
) {
    companion object {
        // kinds
        const val TEXT = 0
        const val PHOTO = 1
        const val VOICE = 2
        const val LOCATION = 3

        const val SENDING = 0
        const val SENT = 1
        const val RECEIVED = 2
        const val FAILED = 3
        const val DELIVERED = 4   // their phone downloaded it
        const val READ = 5        // they opened the chat
    }
}

/** One row on the Chats screen. */
data class ChatSummary(
    @Embedded val contact: ContactEntity,
    val lastBody: String?,
    val lastFromMe: Boolean?,
    val lastAt: Long?,
    val unread: Int,
)
