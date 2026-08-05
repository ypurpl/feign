package purpl.feign.core.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import dagger.hilt.android.qualifiers.ApplicationContext
import purpl.feign.data.model.GeoPoint
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Wraps the official Android Mock-location API for the AOSP GPS/Network providers.
 * No location permission is required: mocking is gated by the developer
 * "Select mock location app" setting. All failures are caught and surfaced as a
 * status/error rather than a crash.
 */
@Singleton
class MockProviders @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val locationManager: LocationManager =
        context.getSystemService(LocationManager::class.java)

    private val known = setOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)

    @Volatile
    private var activeProviders: Set<String> = emptySet()

    val active: Set<String> get() = activeProviders

    /** Registers test providers for [providers] and feeds them [point]. */
    @SuppressLint("MissingPermission")
    fun start(providers: Set<String>, point: GeoPoint): Result<Unit> {
        val chosen = providers.intersect(known)
        return runCatching {
            stop() // ensure clean slate
            chosen.forEach { provider ->
                if (!locationManager.allProviders.contains(provider)) throw IllegalStateException("Provider not present: $provider")
                locationManager.addTestProvider(
                    provider,
                    requiresNetwork = false,
                    requiresSatellite = provider == LocationManager.GPS_PROVIDER,
                    requiresCell = false,
                    hasMonetaryCost = false,
                    supportsAltitude = false,
                    supportsSpeed = false,
                    supportsBearing = false,
                    android.location.Criteria.POWER_LOW,
                    android.location.Criteria.ACCURACY_FINE,
                )
                locationManager.setTestProviderEnabled(provider, true)
            }
            activeProviders = chosen
            update(point)
        }.onFailure { stop() }
    }

    @SuppressLint("MissingPermission")
    fun update(point: GeoPoint) {
        activeProviders.forEach { provider ->
            locationManager.setTestProviderLocation(provider, buildLocation(provider, point))
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        activeProviders.forEach { provider ->
            runCatching { locationManager.setTestProviderEnabled(provider, false) }
            runCatching { locationManager.removeTestProvider(provider) }
        }
        activeProviders = emptySet()
    }

    private fun buildLocation(provider: String, point: GeoPoint): Location =
        Location(provider).apply {
            latitude = point.lat
            longitude = point.lng
            accuracy = 5f
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
        }
}
