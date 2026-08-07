package purpl.feign.core.engine

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import purpl.feign.core.location.GmsFusedMock
import purpl.feign.core.location.MockProviders
import purpl.feign.core.service.MockForegroundService
import purpl.feign.data.model.GeoPoint
import purpl.feign.data.settings.SettingsRepository
import purpl.feign.di.AppScope
import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton

enum class MockMode { IDLE, FIXED, TRIP }

data class TripInfo(
    val start: GeoPoint,
    val end: GeoPoint,
    val durationSec: Int,
    val startedAtMs: Long,
    val pausedAtMs: Long? = null,
    val accumulatedMs: Long = 0,
) {
    val elapsedMs: Long get() = accumulatedMs + (if (pausedAtMs == null) System.currentTimeMillis() - startedAtMs else 0)
    val progress: Float
        get() =  if (durationSec <= 0) 0f
        else (elapsedMs.toFloat() / (durationSec * 1000L).toFloat()).coerceIn(0f, 1f)
    val finished: Boolean get() = elapsedMs >= durationSec * 1000L
}

data class MockUiState(
    val mode: MockMode = MockMode.IDLE,
    val current: GeoPoint? = null,
    val fixed: GeoPoint? = null,
    val trip: TripInfo? = null,
    val providersActive: Set<String> = emptySet(),
    val fusedActive: Boolean = false,
    // Joystick/offset from the anchored fixed position (the favourite is never altered).
    val offsetLat: Double = 0.0,
    val offsetLng: Double = 0.0,
    val error: String? = null,
)

@Singleton
class MockEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    @AppScope private val scope: CoroutineScope,
    private val providers: MockProviders,
    private val gmsFused: GmsFusedMock,
    private val settings: SettingsRepository,
) {
    private val _state = MutableStateFlow(MockUiState())
    val state: StateFlow<MockUiState> = _state.asStateFlow()

    private var ticker: Job? = null

    // ---- Control ----

    fun startFixed(point: GeoPoint) {
        scope.launch { doStartFixed(point) }
    }

    fun setFixed(point: GeoPoint) {
        _state.update { it.copy(fixed = point) }
    }

    fun stop() {
        launchOnScope {
            ticker?.cancel(); ticker = null
            providers.stop().also { _ -> }
            gmsFused.stop()
            _state.update {
                it.copy(mode = MockMode.IDLE, current = null, trip = null, providersActive = emptySet(), fusedActive = false, error = null)
            }
            context.stopService(Intent(context, MockForegroundService::class.java))
        }
    }

    fun startTrip(start: GeoPoint, end: GeoPoint, durationSec: Int) {
        scope.launch {
            val info = TripInfo(start = start, end = end, durationSec = durationSec, startedAtMs = System.currentTimeMillis())
            _state.update { it.copy(trip = info) }
            doStart(MockMode.TRIP, start)
        }
    }

    fun pauseTrip() {
        _state.update { s ->
            val t = s.trip ?: return@update s
            if (t.pausedAtMs == null && !t.finished) s.copy(trip = t.copy(pausedAtMs = System.currentTimeMillis())) else s
        }
    }

    fun resumeTrip() {
        _state.update { s ->
            val t = s.trip ?: return@update s
            if (t.pausedAtMs != null) {
                s.copy(
                    trip = t.copy(
                        startedAtMs = System.currentTimeMillis(),
                        accumulatedMs = t.accumulatedMs + (System.currentTimeMillis() - t.pausedAtMs),
                        pausedAtMs = null,
                    )
                )
            } else s
        }
    }

    fun stopTrip() = stop()

    /**
     * Nudges the reported position. In FIXED mode this offsets from the anchored fixed point,
     * so the fixed/favourite location itself is never changed (only `current` moves).
     */
    fun nudge(dLatDegrees: Double, dLngDegrees: Double) {
        _state.update { s ->
            val base = s.current ?: s.fixed ?: return@update s
            s.copy(
                offsetLat = s.offsetLat + dLatDegrees,
                offsetLng = s.offsetLng + dLngDegrees,
                current = base.nudged(s.offsetLat + dLatDegrees, s.offsetLng + dLngDegrees),
            )
        }
    }

    // ---- Internals ----

    private suspend fun doStartFixed(point: GeoPoint) {
        _state.update { it.copy(fixed = point) }
        doStart(MockMode.FIXED, point)
    }

    private suspend fun doStart(mode: MockMode, startPoint: GeoPoint) {
        val prefs = settings.settings.first()
        val aosp = buildSet {
            if (prefs.gpsProvider) add("gps")
            if (prefs.networkProvider) add("network")
        }

        providers.start(aosp, startPoint).onFailure { e ->
            _state.update { it.copy(error = e.message) }
            return
        }

        var fusedActive = false
        if (prefs.fusedGmsEnabled) {
            gmsFused.start(startPoint).onSuccess { fusedActive = true }
                .onFailure { e -> _state.update { s -> s.copy(error = (s.error ?: "") + "\nFused/GMS: " + (e.message ?: "")) } }
        }

        _state.update { it.copy(mode = mode, current = startPoint, providersActive = aosp, fusedActive = fusedActive, offsetLat = 0.0, offsetLng = 0.0, error = null) }

        // Keep the process alive in the background and show the persistent status.
        ContextCompat.startForegroundService(context, Intent(context, MockForegroundService::class.java))

        startTicker()
    }

    private fun launchOnScope(block: suspend CoroutineScope.() -> Unit) {
        scope.launch { block() }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val s = _state.value
                if (s.mode == MockMode.IDLE) break

                val prefs = settings.settings.first()
                val next = computeNextPosition(s)
                if (next == null) { // trip finished
                    val t = s.trip ?: break
                    if (prefs.continueAfterTrip) {
                        _state.update { it.copy(mode = MockMode.FIXED, current = t.end, fixed = t.end, trip = null) }
                        continue
                    } else {
                        stop(); break
                    }
                }
                try {
                    providers.update(next)
                } catch (e: Exception) {
                    // e.g. the system notification turned mock location off for our app
                    Log.e("MockEngine", "provider update failed", e)
                    stop()
                    _state.update { it.copy(error = e.message ?: "Mock location disabled") }
                    break
                }
                if (s.fusedActive) gmsFused.update(next)
                _state.update { it.copy(current = next) }
                delay(prefs.updateFrequencyMs.coerceAtLeast(100))
            }
            ticker = null
        }
    }

    private fun computeNextPosition(s: MockUiState): GeoPoint? {
        return when (s.mode) {
            MockMode.FIXED -> s.fixed?.nudged(s.offsetLat, s.offsetLng) ?: s.current
            MockMode.TRIP -> {
                val t = s.trip ?: return s.current
                if (t.finished) return null
                interpolate(t.start, t.end, t.progress)
            }
            MockMode.IDLE -> null
        }
    }

    private fun interpolate(a: GeoPoint, b: GeoPoint, t: Float): GeoPoint = GeoPoint(
        lat = a.lat + (b.lat - a.lat) * t,
        lng = a.lng + (b.lng - a.lng) * t,
    )
}
