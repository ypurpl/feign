package purpl.feign.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LatLonFieldTest {
    @Test fun noSpace() { val p = parseLatLon("40.7128,-74.0060"); assertNotNull(p); assertEquals(40.7128, p!!.lat, 1e-6) }
    @Test fun withSpace() { assertNotNull(parseLatLon("40.7128, -74.0060")) }
    @Test fun spaceSeparatedNoComma() { val p = parseLatLon("40.7128 -74.0060"); assertNotNull(p); assertEquals(-74.0060, p!!.lng, 1e-6) }
    @Test fun extraSpaces() { assertNotNull(parseLatLon("  40.7128 ,  -74.0060  ")) }
    @Test fun extraCommasIgnored() { assertNotNull(parseLatLon("40.7128,-74.0060,123")) }
    @Test fun invalidRejected() { assertNull(parseLatLon("abc, -74")); assertNull(parseLatLon("40.7128")); assertNull(parseLatLon("99, -74")) }
    @Test fun formatCanonical() {
        assertEquals("1.5, 2.25", formatLatLon(purpl.feign.data.model.GeoPoint(1.5, 2.25)))
    }
}
