package com.abobakerahmed.rafiq.core

import java.util.TimeZone

/** Whichever location the app is currently using, resolved once so every screen agrees. */
data class Place(
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val timezone: TimeZone,
    val usesDeviceTimezone: Boolean
) {
    val valid: Boolean get() = !latitude.isNaN() && !longitude.isNaN()
}

object Places {

    fun resolve(context: android.content.Context, prefs: Prefs): Place {
        val deviceZone = TimeZone.getDefault()
        return when (prefs.locationMode) {
            Prefs.MODE_CITY -> {
                val lat = prefs.cityLat.toDouble()
                val lon = prefs.cityLon.toDouble()
                val cityZone = prefs.cityTimezone?.let { TimeZone.getTimeZone(it) } ?: deviceZone
                Place(
                    lat, lon,
                    if (Dates.isArabic()) {
                        prefs.cityName ?: ""
                    } else {
                        prefs.cityNameEn
                            ?: CityRepository.all(context).firstOrNull { it.nameAr == prefs.cityName }?.name
                            ?: prefs.cityName?.let { latinOf(it) }
                            ?: ""
                    },
                    if (prefs.useCityTimezone) cityZone else deviceZone,
                    !prefs.useCityTimezone
                )
            }
            Prefs.MODE_MANUAL -> Place(
                prefs.latitude.toDouble(), prefs.longitude.toDouble(),
                prefs.placeLabel(Dates.isArabic())
                    ?: String.format(java.util.Locale.US, "%.2f, %.2f", prefs.latitude, prefs.longitude),
                if (prefs.useCityTimezone && prefs.cityTimezone != null) TimeZone.getTimeZone(prefs.cityTimezone!!) else deviceZone,
                !(prefs.useCityTimezone && prefs.cityTimezone != null)
            )
            else -> {
                // Nothing from the phone yet, which is every fresh install: open on مصر, the first
                // saved place, with its coordinates and its own timezone so the times are filled.
                if (!prefs.hasLocation) {
                    val first = SavedPlaces.DEFAULTS.first()
                    Place(
                        first.latitude, first.longitude, first.label(Dates.isArabic()),
                        TimeZone.getTimeZone(first.timezone), false
                    )
                } else {
                    Place(
                        prefs.latitude.toDouble(), prefs.longitude.toDouble(),
                        prefs.placeLabel(Dates.isArabic())
                            ?: String.format(java.util.Locale.US, "%.2f, %.2f", prefs.latitude, prefs.longitude),
                        deviceZone, true
                    )
                }
            }
        }
    }

    /** Last resort when a name only exists in Arabic: the coordinates are language neutral. */
    private fun latinOf(arabic: String): String? = null

    fun zoneLabel(context: android.content.Context, place: Place): String =
        if (place.usesDeviceTimezone) context.getString(com.abobakerahmed.rafiq.R.string.timezone_device)
        else context.getString(com.abobakerahmed.rafiq.R.string.timezone_location, place.label)
}
