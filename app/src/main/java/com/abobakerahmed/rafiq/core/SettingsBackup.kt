package com.abobakerahmed.rafiq.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Settings as a versioned JSON document, so a later release can migrate an old file
 * instead of rejecting it. Custom sound files are deliberately not included; the UI says so.
 *
 * Since version 2 the document carries the whole settings file: every key the app keeps, with its
 * type, so a backup is a snapshot of the app as it was at that moment and an import puts all of it
 * back — not only the handful of fields the first version knew about.
 */
object SettingsBackup {
    // The one place the app falls back to when a settings file carries no usable location.
    private const val CAIRO = "القاهرة"
    private const val EGYPT = "مصر"
    private const val CAIRO_LAT = 30.06263f
    private const val CAIRO_LON = 31.24967f
    private const val CAIRO_TIMEZONE = "Africa/Cairo"

    const val VERSION = 2

    /**
     * Keys that describe a run of the app rather than a setting: the last alarm pass, how many
     * alarms it placed, the last adhan, the last widget failure. Copying them into another phone
     * would claim things happened there that did not, so they are left out of both directions.
     */
    private val RUNTIME_KEYS = setOf(
        "last_arm_at", "armed_count", "arm_verified", "last_adhan_at", "widget_error",
        "defaults_applied"
    )

    /** The coordinates are written as their own fields below, with the guard against 0/0. */
    private val LOCATION_KEYS = setOf("lat", "lon")

    fun toJson(prefs: Prefs): String {
        val o = JSONObject()
        o.put("format", "rafiq-settings")
        o.put("version", VERSION)
        // The whole settings file first: this is what makes the file a snapshot of everything.
        o.put("prefs", allPrefs(prefs))
        o.put("theme", prefs.theme.name)
        o.put("accent", prefs.accent.name)
        o.put("lang", prefs.lang.name)
        o.put("compact", prefs.compact)
        o.put("method", prefs.method.name)
        o.put("madhab", prefs.madhab.name)
        o.put("highLat", prefs.highLat.name)
        o.put("hijriOffset", prefs.hijriOffset)
        o.put("notifications", prefs.notificationsEnabled)
        o.put("preAdhan", prefs.preAdhanEnabled)
        o.put("preAdhanMinutes", prefs.preAdhanMinutes)
        o.put("iqama", prefs.iqamaEnabled)
        o.put("iqamaMinutes", prefs.iqamaMinutes)
        o.put("soundFajr", prefs.soundFajr)
        o.put("soundOther", prefs.soundOther)
        o.put("soundPre", prefs.soundPrePrayer)
        o.put("soundIqama", prefs.soundIqama)
        o.put("soundAdhkar", prefs.soundAdhkar)
        o.put("locationMode", prefs.locationMode)
        // A phone that has never had a fix carries NaN here, and org.json refuses to write NaN:
        // that single value is what made the whole export fail. It is written as 0 instead.
        o.put("lat", safe(prefs.latitude.toDouble()))
        o.put("lon", safe(prefs.longitude.toDouble()))
        o.put("locationLabel", prefs.locationLabel ?: "")
        o.put("cityName", prefs.cityName ?: "")
        o.put("cityLat", safe(prefs.cityLat.toDouble()))
        o.put("cityLon", safe(prefs.cityLon.toDouble()))
        o.put("cityTimezone", prefs.cityTimezone ?: "")
        o.put("useCityTimezone", prefs.useCityTimezone)
        val prayers = JSONObject()
        for (p in Prayer.entries) prayers.put(p.name, prefs.prayerEnabled(p))
        o.put("prayers", prayers)
        return o.toString(2)
    }

    /** Every key in the settings file, each with the type it was stored as. */
    private fun allPrefs(prefs: Prefs): JSONObject {
        val out = JSONObject()
        for ((key, value) in prefs.sp.all) {
            if (key in RUNTIME_KEYS || key in LOCATION_KEYS) continue
            val entry = JSONObject()
            when (value) {
                is Boolean -> {
                    entry.put("t", "b")
                    entry.put("v", value)
                }
                is Int -> {
                    entry.put("t", "i")
                    entry.put("v", value)
                }
                is Long -> {
                    entry.put("t", "l")
                    entry.put("v", value)
                }
                is Float -> {
                    entry.put("t", "f")
                    entry.put("v", safe(value.toDouble()))
                }
                is String -> {
                    entry.put("t", "s")
                    entry.put("v", value)
                }
                is Set<*> -> {
                    entry.put("t", "set")
                    val array = JSONArray()
                    for (item in value) array.put(item.toString())
                    entry.put("v", array)
                }
                else -> continue
            }
            out.put(key, entry)
        }
        return out
    }

    /** Puts every key of a version 2 document back, typed the way it was read. */
    private fun restorePrefs(prefs: Prefs, dump: JSONObject) {
        val edit = prefs.sp.edit()
        for (key in dump.keys()) {
            if (key in RUNTIME_KEYS || key in LOCATION_KEYS) continue
            val entry = dump.optJSONObject(key) ?: continue
            when (entry.optString("t")) {
                "b" -> edit.putBoolean(key, entry.optBoolean("v"))
                "i" -> edit.putInt(key, entry.optInt("v"))
                "l" -> edit.putLong(key, entry.optLong("v"))
                "f" -> edit.putFloat(key, entry.optDouble("v", 0.0).toFloat())
                "s" -> edit.putString(key, entry.optString("v"))
                "set" -> {
                    val array = entry.optJSONArray("v") ?: JSONArray()
                    val set = LinkedHashSet<String>()
                    for (i in 0 until array.length()) set.add(array.optString(i))
                    edit.putStringSet(key, set)
                }
            }
        }
        edit.apply()
    }

    /** org.json refuses NaN and infinities; a backup writes them as 0 rather than failing. */
    private fun safe(value: Double): Double =
        if (value.isNaN() || value.isInfinite()) 0.0 else value

    /** True when this text is one of our documents that this version can read. */
    fun isValid(json: String): Boolean {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return false
        if (o.optString("format") != "rafiq-settings") return false
        val version = o.optInt("version", 0)
        return version >= 1 && version <= VERSION
    }

    /** Applies a backup, or returns false when the document is not one of ours. */
    fun apply(prefs: Prefs, json: String): Boolean {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return false
        if (o.optString("format") != "rafiq-settings") return false
        val version = o.optInt("version", 0)
        if (version < 1 || version > VERSION) return false

        val dump = o.optJSONObject("prefs")
        if (dump != null) {
            // Version 2: the whole settings file goes back, exactly as it was written, so every
            // setting he changed is restored, not only the handful the first version knew about.
            restorePrefs(prefs, dump)
            restoreLocation(prefs, o)
            restorePrayers(prefs, o)
            return true
        }

        // Version 1: the named fields it carried, in the order they were read.
        prefs.theme = enumOrDefault(o.optString("theme"), ThemeMode.SYSTEM)
        prefs.accent = enumOrDefault(o.optString("accent"), Accent.GOLD)
        prefs.lang = enumOrDefault(o.optString("lang"), AppLang.ARABIC)
        prefs.compact = o.optBoolean("compact", false)
        prefs.method = CalcMethod.from(o.optString("method"))
        prefs.madhab = enumOrDefault(o.optString("madhab"), Madhab.SHAFI)
        prefs.highLat = enumOrDefault(o.optString("highLat"), HighLat.NONE)
        prefs.hijriOffset = o.optInt("hijriOffset", 0)
        prefs.notificationsEnabled = o.optBoolean("notifications", true)
        prefs.preAdhanEnabled = o.optBoolean("preAdhan", false)
        prefs.preAdhanMinutes = o.optInt("preAdhanMinutes", 15)
        prefs.iqamaEnabled = o.optBoolean("iqama", false)
        prefs.iqamaMinutes = o.optInt("iqamaMinutes", 20)
        prefs.soundFajr = o.optString("soundFajr", SoundStore.BUNDLED_FAJR_ALAFASY)
        prefs.soundOther = o.optString("soundOther", SoundStore.BUNDLED_QATAMI)
        prefs.soundPrePrayer = o.optString("soundPre", SoundStore.BUNDLED_PRE_SALLATI)
        prefs.soundIqama = o.optString("soundIqama", SoundStore.BUNDLED_IQAMA_HUSARY)
        prefs.soundAdhkar = o.optString("soundAdhkar", SoundStore.BUNDLED_ADHKAR_ALERT)
        restoreLocation(prefs, o)
        restorePrayers(prefs, o)
        return true
    }

    /**
     * A backup with an empty location block must never leave the app on 0/0 in the ocean.
     * Coordinates are only taken when they are real, and a blank city falls back to Cairo. A
     * position the document already restored — the phone's own fix, a city he picked, or a
     * hand-placed point — is kept as it is, mode included.
     */
    private fun restoreLocation(prefs: Prefs, o: JSONObject) {
        val restored = prefs.hasLocation ||
            (prefs.cityName != null && !prefs.cityLat.isNaN() && !prefs.cityLon.isNaN())
        val lat = o.optDouble("lat", Double.NaN)
        val lon = o.optDouble("lon", Double.NaN)
        if (!lat.isNaN() && !lon.isNaN() && !(lat == 0.0 && lon == 0.0)) {
            prefs.latitude = lat.toFloat()
            prefs.longitude = lon.toFloat()
        }
        val cityName = o.optString("cityName", "").ifBlank { null }
        val cityLat = o.optDouble("cityLat", Double.NaN)
        val cityLon = o.optDouble("cityLon", Double.NaN)
        if (cityName != null && !cityLat.isNaN() && !cityLon.isNaN() && !(cityLat == 0.0 && cityLon == 0.0)) {
            prefs.cityName = cityName
            prefs.cityLat = cityLat.toFloat()
            prefs.cityLon = cityLon.toFloat()
            prefs.cityTimezone = o.optString("cityTimezone", "").ifBlank { CAIRO_TIMEZONE }
            prefs.locationLabel = o.optString("locationLabel", "").ifBlank { cityName }
            prefs.useCityTimezone = o.optBoolean("useCityTimezone", true)
            if (!restored) prefs.locationMode = Prefs.MODE_CITY
        } else if (!restored) {
            prefs.locationMode = Prefs.MODE_CITY
            prefs.cityName = CAIRO
            prefs.cityLat = CAIRO_LAT
            prefs.cityLon = CAIRO_LON
            prefs.cityTimezone = CAIRO_TIMEZONE
            prefs.locationLabel = EGYPT
            prefs.useCityTimezone = true
        }
    }

    /** Which prayers alert, when the document names them. */
    private fun restorePrayers(prefs: Prefs, o: JSONObject) {
        val prayers = o.optJSONObject("prayers") ?: return
        for (p in Prayer.entries) {
            if (prayers.has(p.name)) prefs.setPrayerEnabled(p, prayers.optBoolean(p.name, true))
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback
}
