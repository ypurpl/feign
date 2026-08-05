package purpl.feign.core.location

import android.content.Context
import android.location.Location
import android.location.LocationManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import dagger.hilt.android.qualifiers.ApplicationContext
import purpl.feign.data.model.GeoPoint
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional, gated, experimental fused/GMS mocking via
 * `FusedLocationProviderClient.setMockMode(true)` + `setMockLocation(...)`.
 *
 * Lives in the SAME single APK (gated by a setting, off by default — no second
 * APK / no product flavor / no XAPK). Coverage is OEM/GMS-dependent and may
 * silently fail on some ROMs; every call is best-effort and non-fatal.
 */
@Singleton
class GmsFusedMock @Inject constructor(@ApplicationContext private val context: Context) {

    private val client: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    private var enabled = false

    fun isPlayServicesAvailable(): Boolean = runCatching {
        com.google.android.gms.common.GoogleApiAvailability
            .getInstance()
            .isGooglePlayServicesAvailable(context) == com.google.android.gms.common.ConnectionResult.SUCCESS
    }.getOrDefault(false)

    fun start(point: GeoPoint): Result<Unit> = runCatching {
        if (!isPlayServicesAvailable()) throw IllegalStateException("Google Play services unavailable")
        client.setMockMode(true)
        client.setMockLocation(buildOriginalLocation(point))
        enabled = true
    }

    fun update(point: GeoPoint) {
        if (enabled) runCatching { client.setMockLocation(buildOriginalLocation(point)) }
    }

    fun stop() {
        if (enabled) runCatching { client.setMockMode(false) }
        enabled = false
    }

    private fun buildOriginalLocation(point: GeoPoint): Location =
        Location(LocationManager.GPS_PROVIDER).apply {
            latitude = point.lat
            longitude = point.lng
            accuracy = 5f
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
        }
}
