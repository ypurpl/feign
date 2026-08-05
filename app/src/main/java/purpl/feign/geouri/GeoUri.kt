package purpl.feign.geouri

/**
 * A parsed `geo:` URI, modeled on the well-implemented handling in FakeTraveler
 * (geo scheme, lat,lng + optional `z=` zoom). Extended to also read explicit
 * coordinates from `geo:0,0?q=lat,lng`. No network geocoding is ever attempted.
 *
 * Deliberately free of Android framework dependencies so it is unit-testable on the JVM.
 *
 * Supported forms:
 *  - `geo:lat,lng`
 *  - `geo:lat,lng?z=zoom`
 *  - `geo:0,0?q=lat,lng` (explicit coordinates in the query string)
 */
data class GeoUri(val lat: Double, val lng: Double, val zoom: Double?) {

    fun toGeoIntentData(): String = buildString {
        append("geo:").append(lat).append(',').append(lng)
        if (zoom != null) append("?z=").append(zoom.toInt().coerceAtLeast(0))
    }

    companion object {
        /** Returns null when the string is not a parseable coordinate geo URI. */
        fun parse(geoUri: String): GeoUri? {
            val s = geoUri.trim()
            if (!s.startsWith("geo:", ignoreCase = true)) return null
            val rest = s.substringAfter("geo:")

            val body = rest.substringBefore('?')
            val query = if ('?' in rest) rest.substringAfter('?') else ""
            val params = query.split('&').filter { it.isNotEmpty() }

            var coords = body.split(',').map { it.trim() }
            // geo:0,0?q=lat,lng — prefer explicit coords from q= when body is 0,0.
            if (coords.size == 2 && coords[0].toDoubleOrNull() == 0.0 && coords[1].toDoubleOrNull() == 0.0) {
                val q = params.firstOrNull { it.startsWith("q=") }?.substring(2) ?: return null
                val qParts = q.split(',').map { it.trim() }
                if (qParts.size < 2) return null
                coords = listOf(qParts[0], qParts[1])
            }

            if (coords.size < 2) return null
            val lat = coords[0].toDoubleOrNull() ?: return null
            val lng = coords[1].toDoubleOrNull() ?: return null

            val zoom = params.firstOrNull { it.startsWith("z=") }?.substring(2)?.toDoubleOrNull()
            return GeoUri(lat, lng, zoom)
        }
    }
}
