package purpl.feign.qstile

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import purpl.feign.R
import purpl.feign.core.engine.MockEngine
import purpl.feign.core.engine.MockMode
import purpl.feign.ui.qsdialog.TripDialogActivity
import javax.inject.Inject

/**
 * Quick Settings "Mock trip" tile: tap opens the trip dialog (start/end/duration + controls).
 * Icon reflects trip-running state and progress.
 */
@AndroidEntryPoint
class FeignTripTileService : TileService() {

    @Inject lateinit var engine: MockEngine

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listeningJob: kotlinx.coroutines.Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listeningJob?.cancel()
        listeningJob = scope.launch {
            engine.state.collect { state ->
                updateTile(state.mode == MockMode.TRIP, state.trip?.progress ?: 0f)
            }
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        listeningJob?.cancel()
        listeningJob = null
    }

    override fun onClick() {
        startActivityAndCollapse(PendingIntent.getActivity(this, 0, Intent(this, TripDialogActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
    }

    private fun updateTile(running: Boolean, progress: Float) {
        qsTile ?: return
        val tile = qsTile!!
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(if (running) R.string.tile_trip_running else R.string.tile_trip_idle)
        tile.subtitle = if (running) "${(progress * 100).toInt()}%" else ""
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_trip)
        tile.updateTile()
    }
}
