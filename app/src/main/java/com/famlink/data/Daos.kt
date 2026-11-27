package com.famlink.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY displayName COLLATE NOCASE")
    fun observeAll(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE uid = :uid")
    fun observe(uid: String): Flow<ContactEntity?>

    @Query("SELECT * FROM contacts WHERE uid = :uid")
    suspend fun get(uid: String): ContactEntity?

    @Query("SELECT COUNT(*) FROM contacts")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun upsert(contact: ContactEntity)

    @Query("UPDATE contacts SET verified = 1 WHERE uid = :uid")
    suspend fun markVerified(uid: String)

    @Query("DELETE FROM contacts WHERE uid = :uid")
    suspend fun delete(uid: String)

    @Query(
        """
        SELECT c.*,
          (SELECT m.body   FROM messages m WHERE m.contactUid = c.uid ORDER BY m.sentAt DESC LIMIT 1) AS lastBody,
          (SELECT m.fromMe FROM messages m WHERE m.contactUid = c.uid ORDER BY m.sentAt DESC LIMIT 1) AS lastFromMe,
          (SELECT m.sentAt FROM messages m WHERE m.contactUid = c.uid ORDER BY m.sentAt DESC LIMIT 1) AS lastAt,
          (SELECT COUNT(*) FROM messages m WHERE m.contactUid = c.uid AND m.fromMe = 0 AND m.read = 0) AS unread
        FROM contacts c
        ORDER BY COALESCE(lastAt, c.addedAt) DESC
        """
    )
    fun observeChatSummaries(): Flow<List<ChatSummary>>
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE contactUid = :uid ORDER BY sentAt DESC LIMIT :limit")
    fun observeConversation(uid: String, limit: Int): Flow<List<MessageEntity>>

    /** IGNORE = if we already have this message id, keep ours (dedupes re-delivered messages). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(message: MessageEntity): Long

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun get(id: String): MessageEntity?

    @Query("UPDATE messages SET status = :status WHERE id = :id")
    suspend fun setStatus(id: String, status: Int)

    @Query("SELECT * FROM messages WHERE fromMe = 1 AND status = ${MessageEntity.SENDING}")
    suspend fun pendingOutgoing(): List<MessageEntity>

    @Query("UPDATE messages SET mediaPath = :path WHERE id = :id")
    suspend fun setMediaPath(id: String, path: String)

    /** Received photos/voice notes whose file hasn't been downloaded yet. */
    @Query("SELECT * FROM messages WHERE kind IN (${MessageEntity.PHOTO}, ${MessageEntity.VOICE}) AND fromMe = 0 AND mediaPath IS NULL LIMIT 50")
    suspend fun pendingMediaDownloads(): List<MessageEntity>

    @Query("SELECT mediaPath FROM messages WHERE contactUid = :uid AND mediaPath IS NOT NULL AND mediaPath != ''")
    suspend fun mediaPathsFor(uid: String): List<String>

    /** Receipts only ever move a status forward: SENT -> DELIVERED -> READ. */
    @Query(
        """UPDATE messages SET status = :status
           WHERE fromMe = 1 AND contactUid = :contactUid AND id IN (:ids)
             AND (status IN (${MessageEntity.SENDING}, ${MessageEntity.SENT}, ${MessageEntity.FAILED})
                  OR (status = ${MessageEntity.DELIVERED} AND :status = ${MessageEntity.READ}))"""
    )
    suspend fun applyReceipt(contactUid: String, ids: List<String>, status: Int)

    @Query("SELECT id FROM messages WHERE contactUid = :uid AND fromMe = 0 AND read = 0")
    suspend fun unreadIds(uid: String): List<String>

    @Query("UPDATE messages SET myReaction = :r WHERE id = :id")
    suspend fun setMyReaction(id: String, r: String?)

    @Query("UPDATE messages SET theirReaction = :r WHERE id = :id AND contactUid = :contactUid")
    suspend fun setTheirReaction(id: String, contactUid: String, r: String?)

    @Query("UPDATE messages SET read = 1 WHERE contactUid = :uid AND fromMe = 0 AND read = 0")
    suspend fun markConversationRead(uid: String)

    @Query("DELETE FROM messages WHERE contactUid = :uid")
    suspend fun deleteConversation(uid: String)
}
