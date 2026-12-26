package com.abobakerahmed.rafiq.core

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Downloads the release APK in the background and hands it to Android's installer.
 *
 * The download runs in Android's own DownloadManager, not in an activity: it keeps going when the
 * screen is closed or the app is swiped away, it resumes from where it stopped when the connection
 * drops (the release host answers range requests), and the system posts its notification with the
 * progress percentage. That is why there is no thread and no timer in here any more.
 *
 * The file lands in the app's own external files folder, which the FileProvider shares with the
 * installer and nothing else.
 */
object Updater {

    private const val DIR = "updates"
    private const val NAME = "rafiq-update.apk"

    /** Where the finished APK sits, inside the app's own external files folder. */
    fun target(context: Context): File =
        File(File(context.getExternalFilesDir(null) ?: context.filesDir, DIR).apply { mkdirs() }, NAME)

    /** The state of a download the manager is running, or has finished or failed. */
    data class State(
        val id: Long,
        val status: Int,
        val downloaded: Long,
        val total: Long
    ) {
        val running: Boolean
            get() = status == DownloadManager.STATUS_RUNNING || status == DownloadManager.STATUS_PENDING ||
                status == DownloadManager.STATUS_PAUSED
        val done: Boolean get() = status == DownloadManager.STATUS_SUCCESSFUL
        val failed: Boolean get() = status == DownloadManager.STATUS_FAILED

        /** The percentage the notification shows, from the same two numbers. */
        val percent: Int
            get() = when {
                total > 0 -> ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                done -> 100
                else -> 0
            }
    }

    /**
     * Starts the download in the background. Returns the manager's id for it, or null when the
     * manager refused the request. A previous file and a previous request are dropped first, so a
     * retry never resumes a broken file.
     */
    fun enqueue(context: Context, url: String, title: String): Long? {
        val app = context.applicationContext
        val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return null
        cancel(app)
        runCatching { target(app).delete() }
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            setTitle(title)
            setDescription(app.getString(com.abobakerahmed.rafiq.R.string.update_title))
            setMimeType("application/vnd.android.package-archive")
            // The system's own notification, kept up with the percentage and taken away on a tap.
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(app, null, DIR + "/" + NAME)
            setAllowedOverMetered(true)
            setAllowedOverRoaming(false)
        }
        val id = runCatching { manager.enqueue(request) }.getOrNull() ?: return null
        Prefs(app).updateDownloadId = id
        return id
    }

    /** The id of the last download this app asked for, or -1 when there is none. */
    fun downloadId(context: Context): Long = Prefs(context.applicationContext).updateDownloadId

    /** Asks the manager what has become of that download; null when there is nothing to report. */
    fun state(context: Context): State? {
        val app = context.applicationContext
        val id = downloadId(app)
        if (id < 0) return null
        val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return null
        val cursor = runCatching {
            manager.query(DownloadManager.Query().setFilterById(id))
        }.getOrNull() ?: return null
        return cursor.use { c ->
            if (!c.moveToFirst()) return null
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val soFar = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            State(id, status, soFar, if (total > 0) total else 0)
        }
    }

    /** Removes the manager's copy of the request and the file it wrote, if any. */
    fun cancel(context: Context) {
        val app = context.applicationContext
        val id = downloadId(app)
        if (id >= 0) {
            val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            runCatching { manager?.remove(id) }
            Prefs(app).updateDownloadId = -1L
        }
        runCatching { target(app).delete() }
    }

    /** True when the app may hand an APK to the installer; Android asks for it once. */
    fun canInstall(context: Context): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true

    /** Where Android keeps the switch that lets this app install packages. */
    fun installSettings(context: Context): android.content.Intent =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                .setData(android.net.Uri.parse("package:" + context.packageName))
        } else {
            android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)
        }

    /** Hands the downloaded file to Android's installer through a content uri, never a path. */
    fun install(context: Context, file: File): Boolean {
        val uri = runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context, context.packageName + ".fileprovider", file
            )
        }.getOrNull() ?: return false
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}
