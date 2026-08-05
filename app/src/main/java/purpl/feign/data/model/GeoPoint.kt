package purpl.feign.data.model

/** A geographic coordinate (degrees). */
data class GeoPoint(val lat: Double, val lng: Double) {

    fun rounded(precision: Int = 6): GeoPoint = GeoPoint(
        lat = lat.roundTo(precision),
        lng = lng.roundTo(precision)
    )

    private fun Double.roundTo(precision: Int): Double {
        val factor = 10.0.pow(precision)
        return kotlin.math.round(this * factor) / factor
    }

    /** Rough N/E nudges in degrees. Step is in degrees (1° lat ≈ 111 km). */
    fun nudged(dLat: Double, dLng: Double): GeoPoint =
        GeoPoint(lat = lat + dLat, lng = lng + dLng)

    override fun toString(): String = "$lat,$lng"
}

private fun Double.pow(n: Int): Double = Math.pow(this, n.toDouble())
