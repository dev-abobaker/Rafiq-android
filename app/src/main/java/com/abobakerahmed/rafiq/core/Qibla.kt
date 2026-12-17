package com.abobakerahmed.rafiq.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.PI

object Qibla {
    private const val KAABA_LAT = 21.4224779
    private const val KAABA_LON = 39.8251832

    /** Bearing to the Kaaba from a point, in degrees clockwise from true north. */
    fun bearing(latitude: Double, longitude: Double): Double {
        val phi1 = latitude * PI / 180.0
        val phi2 = KAABA_LAT * PI / 180.0
        val dLon = (KAABA_LON - longitude) * PI / 180.0
        val y = sin(dLon) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
        val deg = atan2(y, x) * 180.0 / PI
        return (deg + 360.0) % 360.0
    }

    /** Shortest signed angle from [from] to [to], in (-180, 180]. */
    fun delta(from: Double, to: Double): Double {
        var d = (to - from) % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }
}
