package purpl.feign.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import purpl.feign.core.engine.MockEngine
import purpl.feign.data.model.GeoPoint
import javax.inject.Inject

/**
 * Handles taps on widget controls ("toggle" start/stop, or "start" a favourite).
 * Injected via Hilt (registered as an explicit-component receiver, not exported).
 */
@AndroidEntryPoint
class FeignWidgetActionReceiver : BroadcastReceiver() {

    @Inject lateinit var engine: MockEngine

    override fun onReceive(context: Context, intent: Intent) {
        val cmd = intent.getStringExtra("cmd")
        when (cmd) {
            "toggle" -> {
                if (engine.state.value.mode != purpl.feign.core.engine.MockMode.IDLE) engine.stop()
                else {
                    val p = engine.state.value.fixed ?: engine.state.value.current
                    if (p != null) engine.startFixed(p)
                }
            }
            "start" -> {
                val lat = intent.getStringExtra("lat")?.toDoubleOrNull()
                val lng = intent.getStringExtra("lng")?.toDoubleOrNull()
                if (lat != null && lng != null) engine.startFixed(GeoPoint(lat, lng))
            }
        }
    }
}
