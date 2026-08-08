package purpl.feign.qstile

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import purpl.feign.R
import purpl.feign.data.model.GeoPoint
import purpl.feign.data.settings.SettingsRepository
import purpl.feign.core.engine.MockEngine
import purpl.feign.core.engine.MockMode
import purpl.feign.ui.qsdialog.FavouritesTileActivity
import javax.inject.Inject

/**
 * Quick Settings "Mock location" tile: tap toggles start/stop.
 * Long-press opens the favourites menu (Android launches the tile's
 * ACTION_QS_TILE_PREFERENCES activity — our dialog-themed screen).
 */
@AndroidEntryPoint
class FeignLocationTileService : TileService() {

    @Inject lateinit var engine: MockEngine
    @Inject lateinit var settings: SettingsRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listeningJob: kotlinx.coroutines.Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listeningJob?.cancel()
        listeningJob = scope.launch {
            engine.state.collect { state ->
                updateTile(state.mode != MockMode.IDLE)
            }
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        listeningJob?.cancel()
        listeningJob = null
    }

    override fun onClick() {
        val state = engine.state.value
        if (state.mode != MockMode.IDLE) {
            engine.stop()
            return
        }
        scope.launch {
            val prefs = settings.settings.first()
            val lat = prefs.lastLat; val lng = prefs.lastLng
            if (lat != null && lng != null) {
                // Start mocking at the last-used location — no app UI shown.
                engine.startFixed(GeoPoint(lat, lng))
            } else {
                // No last-used location → open the favourites menu.
                startActivityAndCollapse(PendingIntent.getActivity(this@FeignLocationTileService, 0, Intent(this@FeignLocationTileService, FavouritesTileActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            }
        }
    }

    private fun updateTile(active: Boolean) {
        qsTile ?: return
        val tile = qsTile!!
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(if (active) R.string.tile_location_on else R.string.tile_location_off)
        tile.subtitle = getString(R.string.tile_location_label)
        tile.icon = Icon.createWithResource(this, if (active) R.drawable.ic_tile_location else R.drawable.ic_tile_location)
        tile.updateTile()
    }

    companion object {
        fun component() = ComponentName(
            "purpl.feign", "purpl.feign.qstile.FeignLocationTileService"
        )
    }
}
