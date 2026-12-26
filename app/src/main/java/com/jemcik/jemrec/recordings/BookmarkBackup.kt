package com.jemcik.jemrec.recordings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import com.jemcik.jemrec.Prefs
import java.security.MessageDigest

/** A user-selected document survives uninstall. Only an explicit Open grants access again. */
internal object BookmarkBackup {
    const val URI = "bookmark_backup_uri"
    private const val HEADER = "JemRec bookmarks v1"
    private const val LIMIT = 8 * 1024 * 1024
    private const val FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    private val row = Regex("[+-][0-9a-f]{64}")

    fun linked(context: Context) = Prefs.of(context).contains(URI)

    fun id(name: String): String = MessageDigest.getInstance("SHA-256")
        .digest(name.toByteArray()).toHexString()

    fun encode(entries: Set<String>): ByteArray {
        val body = entries.sorted().joinToString("\n")
        return "$HEADER\n${id(body)}\n$body".toByteArray().also { require(it.size <= LIMIT) }
    }

    fun decode(bytes: ByteArray): Set<String> {
        val parts = bytes.decodeToString().split('\n', limit = 3)
        require(parts.size == 3 && parts[0] == HEADER && parts[1] == id(parts[2]))
        if (parts[2].isEmpty()) return emptySet()
        val entries = parts[2].lines()
        require(entries.all(row::matches) && entries.distinctBy { it.drop(1) }.size == entries.size)
        return entries.toSet()
    }

    private fun read(context: Context, uri: Uri): ByteArray =
        checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                require(n > 0 && buffer.size() + n <= LIMIT)
                buffer.write(chunk, 0, n)
            }
            buffer.toByteArray()
        }

    private fun write(context: Context, uri: Uri, entries: Set<String>) {
        val bytes = encode(entries)
        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
        check(read(context, uri).contentEquals(bytes))
    }

    @Synchronized
    fun link(context: Context, uri: Uri, restore: Boolean) {
        require(uri.scheme == "content")
        val old = Prefs.of(context).getString(URI, null)
        val bytes = read(context, uri)
        val imported = if (restore) decode(bytes) else {
            require(bytes.isEmpty())
            emptySet()
        }
        val resolver = context.contentResolver
        resolver.takePersistableUriPermission(uri, FLAGS)
        try {
            val keys = imported.mapTo(hashSetOf()) { it.drop(1) }
            val entries = imported + RecordingMarks.Keep.snapshot(context).filter { it.drop(1) !in keys }
            if (!restore || imported != entries) write(context, uri, entries)
            RecordingMarks.Keep.restore(context, imported)
            Prefs.of(context).edit { putString(URI, uri.toString()) }
        } catch (e: Exception) {
            if (old != uri.toString()) runCatching { resolver.releasePersistableUriPermission(uri, FLAGS) }
            throw e
        }
        if (old != null && old != uri.toString()) runCatching { resolver.releasePersistableUriPermission(old.toUri(), FLAGS) }
    }

    @Synchronized
    fun sync(context: Context) {
        val uri = Prefs.of(context).getString(URI, null)?.toUri() ?: return
        val entries = RecordingMarks.Keep.snapshot(context)
        if (decode(read(context, uri)) != entries) write(context, uri, entries)
    }
}
