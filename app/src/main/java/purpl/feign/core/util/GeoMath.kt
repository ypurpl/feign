package purpl.feign.core.util

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import purpl.feign.data.model.GeoPoint

/** Great-circle distance helpers (trip distance, speed, ETA). */
object GeoMath {

    /** Mean earth radius, meters. */
    const val EARTH_RADIUS_M = 6_371_008.8

    /** Haversine distance between two points, in meters. */
    fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLat = lat2 - lat1
        val dLng = Math.toRadians(b.lng - a.lng)
        val h = sin(dLat / 2).let { it * it } +
            cos(lat1) * cos(lat2) * sin(dLng / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Human-readable distance: "850 m" under 1 km, else "12.4 km". */
    fun formatDistance(meters: Double): String = when {
        meters < 1000 -> "${meters.round()} m"
        else -> {
            val km = meters / 1000.0
            val rounded = (km * 10).round() / 10.0
            val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
            "${text} km"
        }
    }

    /**
     * Speed implied by covering [meters] in [seconds], formatted as km/h
     * ("—" when the duration is unknown or zero).
     */
    fun formatSpeed(meters: Double, seconds: Int): String {
        if (seconds <= 0) return "—"
        val kmh = meters / seconds * 3.6
        return if (kmh < 10) {
            val r = (kmh * 10).round() / 10.0
            "${r} km/h"
        } else {
            "${kmh.round()} km/h"
        }
    }

    private fun Double.round(): Long = kotlin.math.round(this).toLong()
}