package com.famlink.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ContactEntity::class, MessageEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun contacts(): ContactDao
    abstract fun messages(): MessageDao

    companion object {
        /** v1 -> v2: photos, voice, location, reactions. A migration keeps existing chats on update. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN kind INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaPath TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN thumb BLOB")
                db.execSQL("ALTER TABLE messages ADD COLUMN width INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN height INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN extra TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN myReaction TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN theirReaction TEXT")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "famlink.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
