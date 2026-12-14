package com.sajjadhossan.superdrive.backup

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class IndexedFile(
    val folder: String,
    val relativePath: String,
    val size: Long,
    val modifiedAt: Long,
    val sha256: String,
    val chatId: Long,
    val messageId: Long,
    val fileId: Int,
    val remoteUniqueId: String,
    val uploadedAt: Long,
)

class BackupIndex(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                folder TEXT NOT NULL,
                relative_path TEXT NOT NULL,
                size INTEGER NOT NULL,
                modified_at INTEGER NOT NULL,
                sha256 TEXT NOT NULL,
                chat_id INTEGER NOT NULL,
                message_id INTEGER NOT NULL,
                file_id INTEGER NOT NULL,
                remote_unique_id TEXT NOT NULL,
                uploaded_at INTEGER NOT NULL,
                UNIQUE(folder, relative_path, size, modified_at)
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun isUploaded(folder: String, relativePath: String, size: Long, modifiedAt: Long): Boolean =
        readableDatabase.rawQuery(
            "SELECT 1 FROM $TABLE WHERE folder = ? AND relative_path = ? AND size = ? AND modified_at = ? LIMIT 1",
            arrayOf(folder, relativePath, size.toString(), modifiedAt.toString()),
        ).use { it.moveToFirst() }

    fun upsert(file: IndexedFile) {
        val values = ContentValues().apply {
            put(COL_FOLDER, file.folder)
            put(COL_RELATIVE_PATH, file.relativePath)
            put(COL_SIZE, file.size)
            put(COL_MODIFIED_AT, file.modifiedAt)
            put(COL_SHA256, file.sha256)
            put(COL_CHAT_ID, file.chatId)
            put(COL_MESSAGE_ID, file.messageId)
            put(COL_FILE_ID, file.fileId)
            put(COL_REMOTE_UNIQUE_ID, file.remoteUniqueId)
            put(COL_UPLOADED_AT, file.uploadedAt)
        }
        writableDatabase.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun filesInFolder(folder: String): List<IndexedFile> =
        readableDatabase.rawQuery(
            "SELECT * FROM $TABLE WHERE folder = ? ORDER BY relative_path",
            arrayOf(folder),
        ).use { cursor -> readAll(cursor) }

    fun allFiles(): List<IndexedFile> =
        readableDatabase.rawQuery("SELECT * FROM $TABLE ORDER BY folder, relative_path", null)
            .use { cursor -> readAll(cursor) }

    fun countInFolder(folder: String): Int =
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE WHERE folder = ?",
            arrayOf(folder),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }

    private fun readAll(cursor: android.database.Cursor): List<IndexedFile> = buildList {
        while (cursor.moveToNext()) {
            add(
                IndexedFile(
                    folder = cursor.getString(cursor.getColumnIndexOrThrow(COL_FOLDER)),
                    relativePath = cursor.getString(cursor.getColumnIndexOrThrow(COL_RELATIVE_PATH)),
                    size = cursor.getLong(cursor.getColumnIndexOrThrow(COL_SIZE)),
                    modifiedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_MODIFIED_AT)),
                    sha256 = cursor.getString(cursor.getColumnIndexOrThrow(COL_SHA256)),
                    chatId = cursor.getLong(cursor.getColumnIndexOrThrow(COL_CHAT_ID)),
                    messageId = cursor.getLong(cursor.getColumnIndexOrThrow(COL_MESSAGE_ID)),
                    fileId = cursor.getInt(cursor.getColumnIndexOrThrow(COL_FILE_ID)),
                    remoteUniqueId = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMOTE_UNIQUE_ID)),
                    uploadedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_UPLOADED_AT)),
                ),
            )
        }
    }

    private companion object {
        const val DATABASE_NAME = "backup_index.db"
        const val DATABASE_VERSION = 1
        const val TABLE = "files"
        const val COL_FOLDER = "folder"
        const val COL_RELATIVE_PATH = "relative_path"
        const val COL_SIZE = "size"
        const val COL_MODIFIED_AT = "modified_at"
        const val COL_SHA256 = "sha256"
        const val COL_CHAT_ID = "chat_id"
        const val COL_MESSAGE_ID = "message_id"
        const val COL_FILE_ID = "file_id"
        const val COL_REMOTE_UNIQUE_ID = "remote_unique_id"
        const val COL_UPLOADED_AT = "uploaded_at"
    }
}
