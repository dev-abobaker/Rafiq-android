package com.abobakerahmed.rafiq.core

import android.app.Activity
import android.content.Context
import android.location.LocationManager
import android.widget.Toast
import com.abobakerahmed.rafiq.R

/**
 * The one way the app asks the phone for a position. The location page and the control on the
 * upcoming-prayer card both come through here, so there is a single path: the permission is
 * checked, the phone's own switch is checked, one fix is requested, the result is written to the
 * same prefs the screens read, and the schedule is re-armed. A fix of 0/0 is not a fix: the last
 * good place is kept and the user is told the update failed.
 */
object LocationRefresh {

    fun run(activity: Activity, onDone: (Boolean) -> Unit) {
        val prefs = Prefs(activity)
        if (!LocationHelper.hasPermission(activity)) {
            // Asking for the permission is the whole job here; the answer comes back to the page.
            if (activity is com.abobakerahmed.rafiq.ui.MainActivity) {
                activity.requestLocationPermission()
            } else {
                androidx.core.app.ActivityCompat.requestPermissions(
                    activity,
                    arrayOf(
                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                        android.Manifest.permission.ACCESS_COARSE_LOCATION
                    ),
                    REQUEST_LOCATION
                )
            }
            onDone(false)
            return
        }
        if (!systemLocationOn(activity)) {
            Toast.makeText(activity, R.string.location_turn_on, Toast.LENGTH_LONG).show()
            runCatching {
                activity.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                )
            }
            onDone(false)
            return
        }
        // Ten minutes is fresh enough to show at once: the position is already on the phone, so
        // there is nothing to wait for. The request still goes out, and a newer fix replaces it.
        val cached = LocationHelper.lastKnown(activity)
        val usable = cached != null && !(cached.latitude == 0.0 && cached.longitude == 0.0) &&
            System.currentTimeMillis() - cached.time < FRESH_MILLIS
        if (cached != null && usable) {
            write(activity, prefs, cached)
            onDone(true)
        } else {
            Toast.makeText(activity, R.string.location_updating, Toast.LENGTH_SHORT).show()
        }
        LocationHelper.requestSingle(activity, maxAgeMillis = 0L) { loc ->
            activity.runOnUiThread {
                val good = loc != null && !(loc.latitude == 0.0 && loc.longitude == 0.0)
                if (!good) {
                    // Only when there is nothing at all: a stale fix is still a fix.
                    val cached = LocationHelper.lastKnown(activity)
                    if (cached != null && !(cached.latitude == 0.0 && cached.longitude == 0.0)) {
                        write(activity, prefs, cached)
                    } else {
                        Toast.makeText(activity, R.string.location_update_failed, Toast.LENGTH_LONG).show()
                    }
                } else {
                    write(activity, prefs, loc!!)
                }
                onDone(good)
            }
        }
    }

    const val REQUEST_LOCATION = 7_301

    /** How old a cached fix may be and still be shown immediately. */
    private const val FRESH_MILLIS = 10 * 60_000L

    /** One place that writes a fix, so both branches store it identically. */
    private fun write(activity: Activity, prefs: Prefs, loc: android.location.Location) {
        prefs.latitude = loc.latitude.toFloat()
        prefs.longitude = loc.longitude.toFloat()
        prefs.locationLabel = LocationHelper.label(activity, loc.latitude, loc.longitude, arabic = true)
        prefs.locationLabelEn = LocationHelper.label(activity, loc.latitude, loc.longitude, arabic = false)
        prefs.locationMode = Prefs.MODE_DEVICE
        PrayerScheduler.arm(activity)
    }

    private fun systemLocationOn(context: Context): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            manager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                @Suppress("DEPRECATION")
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }
}
