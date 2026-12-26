package com.jemcik.jemrec.recordings

import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import android.provider.MediaStore
import android.util.Log
import androidx.core.database.sqlite.transaction

internal sealed interface CallerEdit {
    data object Saved : CallerEdit
    data object LocalOnly : CallerEdit
    data object Failed : CallerEdit
    data class NeedsConsent(val request: IntentSender) : CallerEdit
}

/** User-entered callers, keyed by the original filename like the other recording marks. */
internal class RecordingCallerOverrides(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "recording_callers.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE callers (recording_name TEXT PRIMARY KEY NOT NULL, caller TEXT NOT NULL, retry_at INTEGER DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("ALTER TABLE callers ADD COLUMN retry_at INTEGER DEFAULT 0")
    }

    fun save(recordingName: String, caller: String) {
        val values = ContentValues().apply {
            put("recording_name", recordingName)
            put("caller", caller)
        }
        writableDatabase.replaceOrThrow("callers", null, values)
    }

    /** Null once embedded. Retry a failed migration on a later listing, without
     * reopening every read-only file on each refresh. An explicit edit always tries. */
    private fun embed(context: Context, row: Recording, caller: String): Result<Boolean> {
        val written = runCatching { RecordingTags.writeCaller(context, row, caller) }
        val retry = if (written.getOrDefault(false)) null else System.currentTimeMillis() + RETRY_MS
        writableDatabase.update("callers", ContentValues().apply { put("retry_at", retry) }, "recording_name=?", arrayOf(row.name))
        return written
    }

    private fun all(pending: MutableSet<String>): Map<String, String> = readableDatabase.rawQuery(
        "SELECT recording_name, caller, retry_at FROM callers",
        null,
    ).use { rows ->
        val now = System.currentTimeMillis()
        buildMap {
            while (rows.moveToNext()) {
                val name = rows.getString(0)
                put(name, rows.getString(1))
                if (!rows.isNull(2) && rows.getLong(2) <= now) pending.add(name)
            }
        }
    }

    companion object {
        private const val RETRY_MS = 60 * 60_000L

        @Synchronized
        fun read(context: Context, recordings: List<Recording> = emptyList()): Map<String, String> = try {
            RecordingCallerOverrides(context).use { db ->
                val pending = mutableSetOf<String>()
                val edits = db.all(pending)
                // Edits from v1 may already be marked as read by RecordingMarks.
                if (pending.isNotEmpty()) for (row in recordings) {
                    if (row.name !in pending || !row.canEditCaller || row.expiresAtMillis != null) continue
                    db.embed(context, row, edits.getValue(row.name))
                }
                edits
            }
        } catch (e: SQLiteException) {
            Log.w("JemRec", "Could not read recording caller overrides", e)
            emptyMap()
        }

        /** A stale file must never displace a newer local edit. */
        fun recover(context: Context, edits: Map<String, String>) {
            if (edits.isEmpty()) return
            RecordingCallerOverrides(context).use { db ->
                db.writableDatabase.transaction {
                    for ((name, caller) in edits) {
                        execSQL("INSERT OR IGNORE INTO callers (recording_name, caller, retry_at) VALUES (?, ?, NULL)", arrayOf(name, caller))
                    }
                }
            }
        }

        @Synchronized
        fun edit(context: Context, row: Recording, name: String, ask: Boolean): CallerEdit {
            val caller = name.trim()
            if (!row.canEditCaller || caller.isEmpty()) return CallerEdit.Failed
            return try {
                RecordingCallerOverrides(context).use { db ->
                    db.save(row.name, caller)
                    val written = db.embed(context, row, caller)
                    if (written.getOrDefault(false)) return CallerEdit.Saved
                    if (ask && row.location is MediaStoreItem && written.exceptionOrNull() is SecurityException) {
                        val request = runCatching { MediaStore.createWriteRequest(context.contentResolver, listOf(row.uri)) }
                        request.getOrNull()?.let { return CallerEdit.NeedsConsent(it.intentSender) }
                    }
                    CallerEdit.LocalOnly
                }
            } catch (e: SQLiteException) {
                Log.w("JemRec", "Could not save recording caller override", e)
                CallerEdit.Failed
            }
        }
    }
}
