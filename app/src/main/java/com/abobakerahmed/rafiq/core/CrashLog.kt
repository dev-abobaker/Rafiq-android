package com.abobakerahmed.rafiq.core

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The app's own record of a death. When an exception reaches the top of the process this writes the
 * whole stack trace to Download/Rafiq/, beside the app version, the Android version, the device and
 * the screen he was on, so a crash can be sent to us as a file instead of described.
 *
 * The handler is written to be unable to throw: every step is wrapped, and if the record cannot be
 * written the previous handler still runs and the app dies as it would have.
 */
object CrashLog {

    /** Where the traces go, under the phone's Downloads folder. */
    private const val FOLDER = "Rafiq"
    private const val PREFIX = "rafiq-crash-"

    /** The screen in front when the app died, set by each screen as it opens. */
    @Volatile
    var screen: String = "—"

    /** The last trace written, for the About card to offer. */
    @Volatile
    var lastPath: String? = null

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(app, thread, error) }
            // The app still dies: this only leaves a record behind on the way out.
            if (previous != null) previous.uncaughtException(thread, error)
            else android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    /** Writes one trace and returns where it went, or null when it could not be written. */
    fun record(context: Context, thread: Thread, error: Throwable): String? = runCatching {
        val text = describe(context, thread, error)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val name = PREFIX + stamp + ".txt"
        // A copy the app always owns, so the record exists even when the public folder is closed.
        val own = File(context.getExternalFilesDir(null) ?: context.filesDir, FOLDER)
        runCatching {
            own.mkdirs()
            File(own, name).writeText(text)
        }
        // The copy he can reach: Download/Rafiq on the phone.
        val publicPath = runCatching { writeToDownloads(context, name, text) }.getOrNull()
        lastPath = publicPath ?: File(own, name).absolutePath
        lastPath
    }.getOrNull()

    private fun describe(context: Context, thread: Thread, error: Throwable): String {
        val version = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName + " (" + (if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()) + ")"
        }.getOrDefault("—")
        val when_ = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return buildString {
            appendLine("Rafiq crash record")
            appendLine("Time: " + when_)
            appendLine("App: " + version)
            appendLine("Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")
            appendLine("Device: " + Build.MANUFACTURER + " " + Build.MODEL)
            appendLine("Screen: " + screen)
            appendLine("Thread: " + thread.name)
            appendLine()
            append(Log.getStackTraceString(error))
        }
    }

    /** The public copy, through MediaStore on the versions that own Downloads themselves. */
    private fun writeToDownloads(context: Context, name: String, text: String): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            }
            val uri: Uri = context.contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
            ) ?: return null
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                ?: return null
            return "Download/" + FOLDER + "/" + name
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER)
        dir.mkdirs()
        val file = File(dir, name)
        file.writeText(text)
        return file.absolutePath
    }

    /** The whole text of one record, or null when it is not there any more. */
    fun read(context: Context, name: String): String? = runCatching {
        val own = File(context.getExternalFilesDir(null) ?: context.filesDir, FOLDER)
        File(own, name).readText()
    }.getOrNull()

    /** Deletes the records he picked. The copy in Download/Rafiq goes with the app's own. */
    fun delete(context: Context, names: List<String>) {
        val own = File(context.getExternalFilesDir(null) ?: context.filesDir, FOLDER)
        for (name in names) runCatching { File(own, name).delete() }
    }

    /** The traces already on the phone, newest first. */
    fun traces(context: Context): List<String> {
        val own = File(context.getExternalFilesDir(null) ?: context.filesDir, FOLDER)
        return runCatching {
            own.listFiles()?.filter { it.name.startsWith(PREFIX) }
                ?.sortedByDescending { it.name }?.map { it.name } ?: emptyList()
        }.getOrDefault(emptyList())
    }
}
