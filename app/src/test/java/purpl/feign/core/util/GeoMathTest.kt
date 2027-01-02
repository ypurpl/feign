package purpl.feign.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import purpl.feign.data.model.GeoPoint

class GeoMathTest {

    @Test
    fun `distance of zero`() {
        val p = GeoPoint(51.5074, -0.1278)
        assertEquals(0.0, GeoMath.distanceMeters(p, p), 1e-6)
    }

    @Test
    fun `london to paris is about 334 km`() {
        val london = GeoPoint(51.5074, -0.1278)
        val paris = GeoPoint(48.8566, 2.3522)
        val d = GeoMath.distanceMeters(london, paris)
        // Haversine on these coords ≈ 343.6 km (city-centre pairs vary by source).
        assertTrue("expected ~344km, got ${d / 1000}km", kotlin.math.abs(d - 343_556) < 3_500)
    }

    @Test
    fun `one degree of latitude is about 111 km`() {
        val a = GeoPoint(0.0, 0.0)
        val b = GeoPoint(1.0, 0.0)
        val d = GeoMath.distanceMeters(a, b)
        assertTrue("expected ~111km, got ${d / 1000}km", kotlin.math.abs(d - 111_195) < 500)
    }

    @Test
    fun `symmetric`() {
        val a = GeoPoint(40.7128, -74.0060)
        val b = GeoPoint(34.0522, -118.2437)
        assertEquals(GeoMath.distanceMeters(a, b), GeoMath.distanceMeters(b, a), 1e-6)
    }

    @Test
    fun `format distance`() {
        assertEquals("850 m", GeoMath.formatDistance(850.0))
        assertEquals("12.4 km", GeoMath.formatDistance(12_400.0))
        assertEquals("13 km", GeoMath.formatDistance(12_950.0))
    }

    @Test
    fun `format speed`() {
        assertEquals("—", GeoMath.formatSpeed(1000.0, 0))
        // 10 km in 3600 s = 10 km/h
        assertEquals("10 km/h", GeoMath.formatSpeed(10_000.0, 3600))
    }
}