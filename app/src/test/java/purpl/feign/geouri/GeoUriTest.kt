package purpl.feign.geouri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeoUriTest {

    @Test
    fun parsesBasic() {
        val g = GeoUri.parse("geo:48.8566,2.3522")
        assertEquals(48.8566, g?.lat ?: 0.0, 1e-9)
        assertEquals(2.3522, g?.lng ?: 0.0, 1e-9)
        assertNull(g?.zoom)
    }

    @Test
    fun parsesNegativeCoordinates() {
        val g = GeoUri.parse("geo:-33.8688,151.2093")
        assertEquals(-33.8688, g?.lat ?: 0.0, 1e-9)
        assertEquals(151.2093, g?.lng ?: 0.0, 1e-9)
    }

    @Test
    fun parsesZoomParam() {
        val g = GeoUri.parse("geo:48.8566,2.3522?z=15")
        assertEquals(15.0, g?.zoom ?: 0.0, 1e-9)
    }

    @Test
    fun parsesQueryCoordinatesFromZeroOrigin() {
        val g = GeoUri.parse("geo:0,0?q=40.7128,-74.0060")
        assertEquals(40.7128, g?.lat ?: 0.0, 1e-9)
        assertEquals(-74.0060, g?.lng ?: 0.0, 1e-9)
    }

    @Test
    fun rejectsPlaceNameQuery() {
        // No network geocoding: a named place is not resolvable offline.
        assertNull(GeoUri.parse("geo:0,0?q=Paris"))
    }

    @Test
    fun rejectsNonGeoSchemes() {
        assertNull(GeoUri.parse("https://maps.google.com/?q=48.8566,2.3522"))
        assertNull(GeoUri.parse(""))
        assertNull(GeoUri.parse("geo:onlylat"))
    }
}
