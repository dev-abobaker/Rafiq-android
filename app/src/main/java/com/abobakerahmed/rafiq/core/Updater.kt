package com.abobakerahmed.rafiq.core

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads the release APK and hands it to Android's installer.
 *
 * Nothing here opens a browser: the file comes down inside the app, with its progress reported, and
 * the install intent is handed the file through a FileProvider. A download that fails leaves
 * nothing behind, and a retry starts from an empty file.
 */
object Updater {

    private const val DIR = "updates"
    private const val NAME = "rafiq-update.apk"

    /** Where the update is being written; the `.part` name means it is not a complete file yet. */
    fun target(context: Context): File = File(File(context.cacheDir, DIR).apply { mkdirs() }, NAME)
    private fun partial(context: Context): File = File(target(context).parentFile, NAME + ".part")

    /** Removes anything left from an earlier attempt, so a retry never resumes a broken file. */
    fun clear(context: Context) {
        runCatching { partial(context).delete() }
        runCatching { target(context).delete() }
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

    /**
     * Downloads [url] to the cache, reporting bytes as they land. [onDone] gets the finished file,
     * or null when the download failed — in which case no partial file is left on disk.
     */
    fun download(
        context: Context,
        url: String,
        onProgress: (Long, Long) -> Unit,
        onDone: (File?) -> Unit
    ) {
        val app = context.applicationContext
        clear(app)
        val thread = Thread {
            var connection: HttpURLConnection? = null
            val part = partial(app)
            var ok = false
            try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 20000
                    setRequestProperty("User-Agent", "Rafiq/" + com.abobakerahmed.rafiq.BuildConfig.VERSION_NAME)
                }
                val status = connection.responseCode
                if (status !in 200..299) throw java.io.IOException("HTTP " + status)
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var sent = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            sent += read
                            onProgress(sent, total)
                        }
                        output.flush()
                    }
                }
                // A truncated answer is a failed download, not an installable file.
                if (total > 0 && part.length() != total) throw java.io.IOException("short file")
                val done = target(app)
                if (done.exists()) done.delete()
                ok = part.renameTo(done) && done.length() > 0
                if (!ok) throw java.io.IOException("rename failed")
            } catch (t: Throwable) {
                ok = false
            } finally {
                runCatching { connection?.disconnect() }
                if (!ok) clear(app)
            }
            onDone(if (ok) target(app) else null)
        }
        thread.isDaemon = true
        thread.start()
    }

    /** Hands the file to Android's installer through a content uri, never a file path. */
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
