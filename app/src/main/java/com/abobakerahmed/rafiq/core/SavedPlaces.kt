package com.abobakerahmed.rafiq.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/** A place the user keeps: its name, its coordinates and its own timezone. */
data class SavedPlace(
    val name: String,
    val nameEn: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String
) {
    fun label(arabic: Boolean): String = if (arabic) name else nameEn.ifBlank { name }
}

/** The saved places, kept as JSON in the app's preferences. */
object SavedPlaces {

    private const val KEY = "saved_places"

    /** Cairo and Makkah, the two he starts from, so the list is never empty on a fresh install. */
    val DEFAULTS = listOf(
        SavedPlace("مصر", "Egypt", 30.06263, 31.24967, "Africa/Cairo"),
        SavedPlace("مكة", "Makkah", 21.42250, 39.82620, "Asia/Riyadh")
    )

    fun all(prefs: Prefs): List<SavedPlace> {
        val raw = prefs.sp.getString(KEY, null)
        if (raw == null) {
            store(prefs, DEFAULTS)
            return DEFAULTS
        }
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val o = array.optJSONObject(index) ?: return@mapNotNull null
                SavedPlace(
                    o.optString("name"),
                    o.optString("name_en"),
                    o.optDouble("lat", Double.NaN),
                    o.optDouble("lon", Double.NaN),
                    o.optString("tz", TimeZone.getDefault().id)
                )
            }.filter { !it.latitude.isNaN() && !it.longitude.isNaN() }
        }.getOrDefault(emptyList())
    }

    private fun store(prefs: Prefs, list: List<SavedPlace>) {
        val array = JSONArray()
        for (place in list) {
            array.put(
                JSONObject()
                    .put("name", place.name)
                    .put("name_en", place.nameEn)
                    .put("lat", place.latitude)
                    .put("lon", place.longitude)
                    .put("tz", place.timezone)
            )
        }
        prefs.sp.edit().putString(KEY, array.toString()).apply()
    }

    fun add(prefs: Prefs, place: SavedPlace) {
        val list = all(prefs).filterNot {
            kotlin.math.abs(it.latitude - place.latitude) < 0.01 &&
                kotlin.math.abs(it.longitude - place.longitude) < 0.01
        }.toMutableList()
        list.add(0, place)
        store(prefs, list)
    }

    fun remove(prefs: Prefs, place: SavedPlace) {
        store(
            prefs,
            all(prefs).filterNot {
                kotlin.math.abs(it.latitude - place.latitude) < 0.0001 &&
                    kotlin.math.abs(it.longitude - place.longitude) < 0.0001
            }
        )
    }

    /** Today's prayer times at that place, in its own zone. */
    fun times(prefs: Prefs, place: SavedPlace): Map<Prayer, Int>? {
        val zone = runCatching { TimeZone.getTimeZone(place.timezone) }.getOrDefault(TimeZone.getDefault())
        val local = Calendar.getInstance(zone)
        val offset = zone.getOffset(local.timeInMillis) / 3_600_000.0
        return Schedule.calculator(prefs).timesFor(
            local.get(Calendar.YEAR),
            local.get(Calendar.MONTH) + 1,
            local.get(Calendar.DAY_OF_MONTH),
            place.latitude,
            place.longitude,
            offset
        )
    }

    /** The place the app is using right now, as a saved-place record. */
    fun current(context: android.content.Context, prefs: Prefs): SavedPlace? {
        val place = Places.resolve(context, prefs)
        if (!place.valid) return null
        // The name must belong to the coordinates being saved. On the device position that is the
        // device label, never the city name left over from whatever place was chosen before.
        val device = prefs.locationMode == Prefs.MODE_DEVICE
        val name = if (device) {
            prefs.locationLabel?.takeIf { it.isNotBlank() } ?: place.label
        } else {
            prefs.cityName?.takeIf { it.isNotBlank() } ?: place.label
        }
        val nameEn = if (device) {
            prefs.locationLabelEn?.takeIf { it.isNotBlank() }
                ?: prefs.locationLabel?.takeIf { it.isNotBlank() } ?: place.label
        } else {
            prefs.cityNameEn?.takeIf { it.isNotBlank() } ?: place.label
        }
        return SavedPlace(
            name, nameEn,
            place.latitude, place.longitude,
            if (device) place.timezone.id else (prefs.cityTimezone ?: place.timezone.id)
        )
    }

    /** Makes a saved place the one the app uses. */
    fun select(prefs: Prefs, place: SavedPlace) {
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = place.name
        prefs.cityNameEn = place.nameEn
        prefs.cityLat = place.latitude.toFloat()
        prefs.cityLon = place.longitude.toFloat()
        prefs.cityTimezone = place.timezone
        prefs.locationLabel = place.name
        prefs.locationLabelEn = place.nameEn
    }
}
