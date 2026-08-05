package purpl.feign.geouri

import android.net.Uri

/**
 * A parsed `geo:` URI, modeled on the well-implemented handling in FakeTraveler
 * (geo scheme, lat,lng + optional `z=` zoom). Extended to also read explicit
 * coordinates from `geo:0,0?q=lat,lng`. No network geocoding is ever attempted.
 *
 * Supported forms:
 *  - `geo:lat,lng`
 *  - `geo:lat,lng?z=zoom`
 *  - `geo:0,0?q=lat,lng` (explicit coordinates in the query string)
 */
data class GeoUri(val lat: Double, val lng: Double, val zoom: Double?) {

    fun toGeoIntentData(): String =
        buildString {
            append("geo:").append(lat).append(',').append(lng)
            if (zoom != null) append("?z=").append(zoom.toInt().coerceAtLeast(0))
        }

    companion object {
        /** Returns null when the string is not a parseable coordinate geo URI. */
        fun parse(geoUri: String): GeoUri? {
            return runCatching {
                val uri = Uri.parse(geoUri.trim())
                if (uri.scheme?.lowercase() != "geo") return null

                val specific = uri.schemeSpecificPart ?: return null
                val body = specific.substringBefore('?')
                val query = specific.substringAfter('?', missingDelimiterValue = "")

                var coords = body.split(',').map { it.trim() }
                // geo:0,0?q=lat,lng — prefer explicit coords from q= when body is 0,0.
                if (coords.size == 2 && coords[0].toDoubleOrNull() == 0.0 && coords[1].toDoubleOrNull() == 0.0) {
                    val q = parsedQuery(query)["q"] ?: return null
                    val qParts = q.split(',').map { it.trim() }
                    if (qParts.size >= 2) coords = listOf(qParts[0], qParts[1])
                }

                if (coords.size < 2) return null
                val lat = coords[0].toDoubleOrNull() ?: return null
                val lng = coords[1].toDoubleOrNull() ?: return null

                val zoom = parsedQuery(query)["z"]?.toDoubleOrNull()
                GeoUri(lat, lng, zoom)
            }.getOrNull()
        }

        private fun parsedQuery(query: String): Map<String, String> {
            if (query.isEmpty()) return emptyMap()
            return query.split('&').mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx < 0) pair to "" else pair.substring(0, idx) to pair.substring(idx + 1)
            }.toMap()
        }
    }
}
