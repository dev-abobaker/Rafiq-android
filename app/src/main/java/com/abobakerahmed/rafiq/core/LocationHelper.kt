package com.abobakerahmed.rafiq.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import java.util.Locale

object LocationHelper {

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun lastKnown(context: Context): Location? {
        if (!hasPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val candidates = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        return candidates.maxByOrNull { it.time }
    }

    /** One-shot fix; calls back on the calling thread with whatever the system can give. */
    fun requestSingle(
        context: Context,
        maxAgeMillis: Long = 10 * 60_000L,
        onResult: (Location?) -> Unit
    ) {
        val known = lastKnown(context)
        // A refresh asks for maxAgeMillis = 0, so a cached fix never satisfies it.
        if (maxAgeMillis > 0 && known != null && System.currentTimeMillis() - known.time < maxAgeMillis) {
            onResult(known)
            return
        }
        if (!hasPermission(context)) {
            onResult(known)
            return
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            onResult(known)
            return
        }
        // 1.0.0's own path, restored: the network provider, then the GPS one, one update, and
        // whatever the phone answers — no ceiling, no provider guessing, no error of our own.
        val provider = when {
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        if (provider == null) {
            onResult(known)
            return
        }
        runCatching {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(provider, { loc -> onResult(loc ?: known) }, null)
        }.onFailure { onResult(known) }
    }

    /** City-level label, or coordinates when the geocoder cannot answer offline. */
    fun label(context: Context, latitude: Double, longitude: Double, arabic: Boolean = Dates.isArabic()): String {
        val geocoder = Geocoder(context, if (arabic) Locale("ar") else Locale.US)
        val fallback = String.format(Locale.US, "%.2f, %.2f", latitude, longitude)
        if (!Geocoder.isPresent()) return fallback
        return try {
            @Suppress("DEPRECATION")
            val results = geocoder.getFromLocation(latitude, longitude, 1)
            val a = results?.firstOrNull() ?: return fallback
            val city = a.locality ?: a.subAdminArea ?: a.adminArea
            val country = a.countryName
            listOfNotNull(city, country).distinct().joinToString(Dates.separator()).ifBlank { fallback }
        } catch (t: Throwable) {
            fallback
        }
    }

    fun isProbablyEmulator(): Boolean =
        Build.FINGERPRINT.startsWith("generic") || Build.MODEL.contains("Emulator", ignoreCase = true)
}
