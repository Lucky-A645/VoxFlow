package com.voxflow.app.core

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteStatement
import java.util.concurrent.Executors

data class HistoryEntry(
    val id: Long,
    val rawText: String,
    val cleanText: String,
    val modelUsed: String,
    val packageName: String,
    val timestamp: Long
)

class HistoryDb(private val context: Context) {

    private val dbHelper = DbHelper(context)
    private val executor = Executors.newSingleThreadExecutor()

    companion object {
        private const val MAX_ENTRIES = 500
    }

    fun insert(rawText: String, cleanText: String, modelUsed: String, packageName: String, callback: (Long) -> Unit) {
        executor.execute {
            val db = dbHelper.writableDatabase
            val stmt = db.compileStatement(
                "INSERT INTO history (raw_text, clean_text, model_used, package_name, timestamp) VALUES (?, ?, ?, ?, ?)"
            )
            stmt.bindString(1, rawText)
            stmt.bindString(2, cleanText)
            stmt.bindString(3, modelUsed)
            stmt.bindString(4, packageName)
            stmt.bindLong(5, System.currentTimeMillis())
            val id = stmt.executeInsert()
            stmt.close()
            enforceMaxEntries(db)
            callback(id)
        }
    }

    fun search(query: String, callback: (List<HistoryEntry>) -> Unit) {
        executor.execute {
            val db = dbHelper.readableDatabase
            val sql = if (query.isBlank()) {
                "SELECT id, raw_text, clean_text, model_used, package_name, timestamp FROM history ORDER BY timestamp DESC LIMIT 200"
            } else {
                "SELECT id, raw_text, clean_text, model_used, package_name, timestamp FROM history WHERE clean_text LIKE ? ORDER BY timestamp DESC LIMIT 200"
            }
            val cursor = if (query.isBlank()) {
                db.rawQuery(sql, null)
            } else {
                db.rawQuery(sql, arrayOf("%$query%"))
            }
            val results = mutableListOf<HistoryEntry>()
            while (cursor.moveToNext()) {
                results.add(HistoryEntry(
                    id = cursor.getLong(0),
                    rawText = cursor.getString(1),
                    cleanText = cursor.getString(2),
                    modelUsed = cursor.getString(3),
                    packageName = cursor.getString(4),
                    timestamp = cursor.getLong(5)
                ))
            }
            cursor.close()
            callback(results)
        }
    }

    fun delete(id: Long, callback: () -> Unit) {
        executor.execute {
            val db = dbHelper.writableDatabase
            db.delete("history", "id = ?", arrayOf(id.toString()))
            callback()
        }
    }

    fun clearAll(callback: () -> Unit) {
        executor.execute {
            val db = dbHelper.writableDatabase
            db.delete("history", null, null)
            callback()
        }
    }

    private fun enforceMaxEntries(db: SQLiteDatabase) {
        val cursor = db.rawQuery("SELECT COUNT(*) FROM history", null)
        cursor.moveToFirst()
        val count = cursor.getInt(0)
        cursor.close()
        if (count > MAX_ENTRIES) {
            val deleteCount = count - MAX_ENTRIES
            db.execSQL("DELETE FROM history WHERE id IN (SELECT id FROM history ORDER BY timestamp ASC LIMIT $deleteCount)")
        }
    }

    fun shutdown() {
        executor.shutdown()
        dbHelper.close()
    }

    private class DbHelper(context: Context) : SQLiteOpenHelper(context, "voxflow_history.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    raw_text TEXT NOT NULL,
                    clean_text TEXT NOT NULL,
                    model_used TEXT NOT NULL,
                    package_name TEXT NOT NULL,
                    timestamp INTEGER NOT NULL
                )
            """.trimIndent())
            db.execSQL("CREATE INDEX idx_history_timestamp ON history(timestamp DESC)")
            db.execSQL("CREATE INDEX idx_history_clean_text ON history(clean_text)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS history")
            onCreate(db)
        }
    }
}