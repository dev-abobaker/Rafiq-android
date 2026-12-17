package com.abobakerahmed.rafiq.core

import org.json.JSONObject

/**
 * Settings as a versioned JSON document, so a later release can migrate an old file
 * instead of rejecting it. Custom sound files are deliberately not included; the UI says so.
 */
object SettingsBackup {

    const val VERSION = 1

    fun toJson(prefs: Prefs): String {
        val o = JSONObject()
        o.put("format", "rafiq-settings")
        o.put("version", VERSION)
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
        prefs.locationMode = o.optString("locationMode", Prefs.MODE_DEVICE)
        prefs.latitude = o.optDouble("lat", Double.NaN).toFloat()
        prefs.longitude = o.optDouble("lon", Double.NaN).toFloat()
        prefs.locationLabel = o.optString("locationLabel", "").ifBlank { null }
        prefs.cityName = o.optString("cityName", "").ifBlank { null }
        prefs.cityLat = o.optDouble("cityLat", Double.NaN).toFloat()
        prefs.cityLon = o.optDouble("cityLon", Double.NaN).toFloat()
        prefs.cityTimezone = o.optString("cityTimezone", "").ifBlank { null }
        prefs.useCityTimezone = o.optBoolean("useCityTimezone", true)
        val prayers = o.optJSONObject("prayers")
        if (prayers != null) {
            for (p in Prayer.entries) {
                if (prayers.has(p.name)) prefs.setPrayerEnabled(p, prayers.optBoolean(p.name, true))
            }
        }
        return true
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback
}
