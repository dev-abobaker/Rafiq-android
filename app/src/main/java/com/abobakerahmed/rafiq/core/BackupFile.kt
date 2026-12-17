package com.abobakerahmed.rafiq.core

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes a backup into Download/Rafiq on the phone, where the user can find it in Files.
 *
 * On Android 10 and later a plain file write into Download is refused under scoped storage, so the
 * file goes through MediaStore with a RELATIVE_PATH, which needs no permission and no folder grant
 * from the user. Below Android 10 the same path is written directly, which needs the storage
 * permission the manifest asks for up to API 28.
 */
object BackupFile {

    const val FOLDER = "Rafiq"
    private const val MIME = "application/json"

    fun fileName(now: Date = Date()): String =
        "Rafiq-Backup-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(now) + ".json"

    /** Where the file goes, as the user will see it in Files. */
    fun displayPath(name: String): String = "Download/" + FOLDER + "/" + name

    /**
     * Writes [json] and returns the path as the user will see it, or null when the write failed.
     * The bytes are read back from the destination before this reports success.
     */
    fun write(context: Context, json: String, name: String = fileName()): String? {
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeMediaStore(context, name, json)
        } else {
            writeDirect(name, json)
        }
        return if (ok) displayPath(name) else null
    }

    private fun writeMediaStore(context: Context, name: String, json: String): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = runCatching { resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) }
            .getOrNull() ?: return false
        val wrote = runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray())
                out.flush()
            } ?: return false
            true
        }.getOrDefault(false)
        if (!wrote) {
            runCatching { resolver.delete(uri, null, null) }
            return false
        }
        val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        runCatching { resolver.update(uri, published, null, null) }
        // Read it back from the destination: the point of a backup is that it is there.
        val back = runCatching {
            resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        // Read back and checked: a truncated or garbled write must never report success.
        return back != null && back == json && SettingsBackup.isValid(back)
    }

    private fun writeDirect(name: String, json: String): Boolean {
        return runCatching {
            @Suppress("DEPRECATION")
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val dir = File(downloads, FOLDER)
            if (!dir.exists() && !dir.mkdirs()) return false
            val file = File(dir, name)
            file.writeText(json)
            val back = file.readText()
            back == json && SettingsBackup.isValid(back)
        }.getOrDefault(false)
    }
}
