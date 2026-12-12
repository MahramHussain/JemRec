package com.jemcik.jemrec.recordings

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

/** User-entered callers, keyed by the original filename like the other recording marks. */
internal class RecordingCallerOverrides(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "recording_callers.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE callers (recording_name TEXT PRIMARY KEY NOT NULL, caller TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) =
        error("No migration for recording callers from $oldVersion to $newVersion")

    fun save(recordingName: String, caller: String) {
        val values = ContentValues().apply {
            put("recording_name", recordingName)
            put("caller", caller)
        }
        writableDatabase.replaceOrThrow("callers", null, values)
    }

    fun all(): Map<String, String> = readableDatabase.rawQuery(
        "SELECT recording_name, caller FROM callers",
        null,
    ).use { rows ->
        buildMap {
            while (rows.moveToNext()) put(rows.getString(0), rows.getString(1))
        }
    }

    companion object {
        fun read(context: Context): Map<String, String> = try {
            RecordingCallerOverrides(context).use { it.all() }
        } catch (e: SQLiteException) {
            Log.w("JemRec", "Could not read recording caller overrides", e)
            emptyMap()
        }
    }
}
