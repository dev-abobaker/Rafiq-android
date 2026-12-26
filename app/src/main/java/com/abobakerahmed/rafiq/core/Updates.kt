package com.abobakerahmed.rafiq.core

import android.content.Context
import android.content.pm.PackageManager
import com.abobakerahmed.rafiq.BuildConfig
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks GitHub whether a newer release exists.
 *
 * Two numbers decide it: the version and the build. The installed pair is read from the
 * system for this package, never from a compiled constant, so the app can never show a version that
 * is not the one on the phone. The release's pair comes from its tag: `v9.9.9-9` is version 9.9.9,
 * build 9, and a tag with no hyphen is build 0, so `v9.9.9` reads as version 9.9.9, build 0.
 *
 * Nothing is installed from here: when a newer release is found the app downloads its asset and
 * hands it to Android, which installs it on the user's own tap.
 *
 * Point it at another repository by changing [REPO] and [RELEASES_API] together; the APK it names
 * in the answer is the release asset whose name starts with [ASSET_PREFIX].
 */
object Updates {

    const val REPO = "Dev-Abobaker/Rafiq-android"
    const val RELEASES_API = "https://api.github.com/repos/Dev-Abobaker/Rafiq-android/releases/latest"
    const val ASSET_PREFIX = "Rafiq-"

    /** The page a person can open to read the release and download it. */
    const val RELEASES_PAGE = "https://github.com/Dev-Abobaker/Rafiq-android/releases/latest"

    /** What is installed on this phone, read from the system rather than from a constant. */
    data class Installed(val version: String, val build: Long)

    /** Why a check did not produce an answer, so the screen can say something true. */
    enum class Reason { NOT_FOUND, RATE_LIMIT, NETWORK, SERVER, PARSE }

    sealed class Result {
        data class Newer(
            val version: String,
            val build: Long,
            val page: String,
            val asset: String?
        ) : Result()

        data class Current(val version: String, val build: Long) : Result()
        data class Failed(val reason: Reason, val status: Int) : Result()
    }

    /**
     * The version and the build actually installed for this package. If the system cannot answer,
     * the compiled values are the last resort — but the answer normally comes from the system.
     */
    fun installed(context: Context): Installed {
        val app = context.applicationContext
        return runCatching {
            val pm = app.packageManager
            val info = if (android.os.Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(app.packageName, 0)
            }
            val build = androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info)
            Installed(info.versionName ?: "0", build)
        }.getOrElse { Installed(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong()) }
    }

    /**
     * The installed version and build as the app prints them: 9.9.9 (9). One function for every
     * surface that shows a version, so no screen can carry its own copy of the number.
     */
    fun installedLabel(context: Context): String {
        val mine = installed(context)
        return label(mine.version, mine.build)
    }

    /**
     * The one form the app prints a version in, exactly as he writes it: V9.9.9-(9): a capital V,
     * the version name, then the version code in brackets. Just V9.9.9 when there is no code.
     */
    fun label(version: String, build: Long): String =
        if (build > 0) "V" + version + "-(" + build + ")" else "V" + version

    /** Runs the request off the main thread and hands the answer back on it. */
    fun check(context: Context, onResult: (Result) -> Unit) {
        val mine = installed(context)
        val thread = Thread {
            val result = runCatching { fetch(mine) }.getOrElse { error ->
                when (error) {
                    is IOException -> Result.Failed(Reason.NETWORK, 0)
                    is org.json.JSONException -> Result.Failed(Reason.PARSE, 0)
                    else -> Result.Failed(Reason.SERVER, 0)
                }
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post { onResult(result) }
        }
        thread.isDaemon = true
        thread.start()
    }

    private fun fetch(mine: Installed): Result {
        val connection = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            // GitHub rejects requests with no User-Agent, so this one always goes out.
            setRequestProperty("User-Agent", "Rafiq/" + mine.version + "-" + mine.build)
        }
        try {
            val status = connection.responseCode
            if (status != 200) {
                val reason = when {
                    status == 404 -> Reason.NOT_FOUND
                    status == 403 || status == 429 -> Reason.RATE_LIMIT
                    else -> Reason.SERVER
                }
                return Result.Failed(reason, status)
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return parse(body, mine)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * A release tag as its two numbers: `v9.9.9-9` is 9.9.9 and 9, and a tag with no hyphen is
     * build 0, so `v9.9.9` is 9.9.9 and 0.
     */
    fun parseTag(tag: String): Pair<String, Long>? {
        val clean = tag.trim().removePrefix("v").removePrefix("V")
        if (clean.isEmpty()) return null
        val dash = clean.indexOf('-')
        val version = if (dash >= 0) clean.substring(0, dash).trim() else clean
        val build = if (dash >= 0) clean.substring(dash + 1).trim().toLongOrNull() ?: 0L else 0L
        if (version.isEmpty()) return null
        return version to build
    }

    /** Turns a release payload into an answer. Separate from the request so it can be checked offline. */
    fun parse(body: String, mine: Installed): Result {
        val json = JSONObject(body)
        val tag = json.optString("tag_name")
        val parsed = parseTag(tag) ?: return Result.Failed(Reason.PARSE, 0)
        val page = json.optString("html_url").ifBlank { null }
            ?: return Result.Failed(Reason.PARSE, 0)
        val (version, build) = parsed
        val assets = json.optJSONArray("assets")
        var asset: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val url = assets.optJSONObject(i)?.optString("browser_download_url") ?: continue
                if (url.substringAfterLast('/').startsWith(ASSET_PREFIX)) { asset = url; break }
            }
        }
        return if (isNewer(version, build, mine.version, mine.build)) {
            Result.Newer(version, build, page, asset)
        } else {
            Result.Current(version, build)
        }
    }

    /**
     * A strictly higher version is an update; with the same version, a strictly higher build is an
     * update; anything equal or lower is not.
     */
    fun isNewer(
        candidateVersion: String,
        candidateBuild: Long,
        currentVersion: String,
        currentBuild: Long
    ): Boolean {
        val order = compareVersions(candidateVersion, currentVersion)
        return if (order != 0) order > 0 else candidateBuild > currentBuild
    }

    /** The dotted numbers compared part by part, with a missing part counting as zero. */
    private fun compareVersions(candidate: String, current: String): Int {
        val a = candidate.split('.').map { it.trim().toIntOrNull() ?: 0 }
        val b = current.split('.').map { it.trim().toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }
}
