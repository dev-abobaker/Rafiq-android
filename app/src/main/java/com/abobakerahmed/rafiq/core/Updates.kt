package com.abobakerahmed.rafiq.core

import com.abobakerahmed.rafiq.BuildConfig
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks GitHub whether a newer release exists.
 *
 * Nothing is downloaded or installed from here: when a newer version is found the app offers the
 * release page, and the user opens it in the browser and installs the APK himself. Android only
 * lets an app install a package from a user's own tap, so that is the whole flow.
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

    /** Why a check did not produce an answer, so the screen can say something true. */
    enum class Reason { NOT_FOUND, RATE_LIMIT, NETWORK, SERVER, PARSE }

    sealed class Result {
        data class Newer(val version: String, val page: String, val asset: String?) : Result()
        data class Current(val version: String) : Result()
        data class Failed(val reason: Reason, val status: Int) : Result()
    }

    /** Runs the request off the main thread and hands the answer back on it. */
    fun check(onResult: (Result) -> Unit) {
        val thread = Thread {
            val result = runCatching { fetch() }.getOrElse { error ->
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

    private fun fetch(): Result {
        val connection = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            // GitHub rejects requests with no User-Agent, so this one always goes out.
            setRequestProperty("User-Agent", "Rafiq/" + BuildConfig.VERSION_NAME)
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
            return parse(body, BuildConfig.VERSION_NAME)
        } finally {
            connection.disconnect()
        }
    }

    /** Turns a release payload into an answer. Separate from the request so it can be checked offline. */
    fun parse(body: String, currentVersion: String): Result {
        val json = JSONObject(body)
        val tag = json.optString("tag_name").trim().removePrefix("v").removePrefix("V")
        val page = json.optString("html_url").ifBlank { null }
        if (tag.isEmpty() || page == null) return Result.Failed(Reason.PARSE, 0)
        val assets = json.optJSONArray("assets")
        var asset: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val url = assets.optJSONObject(i)?.optString("browser_download_url") ?: continue
                if (url.substringAfterLast('/').startsWith(ASSET_PREFIX)) { asset = url; break }
            }
        }
        return if (isNewer(tag, currentVersion)) Result.Newer(tag, page, asset) else Result.Current(tag)
    }

    /** True when [candidate] is a later version than [current], comparing the dotted numbers. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.').mapNotNull { it.toIntOrNull() }
        val b = current.split('.').mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
