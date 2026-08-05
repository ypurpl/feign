package purpl.feign.core.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import purpl.feign.core.engine.MockEngine
import javax.inject.Inject

/**
 * Handles notification / widget control actions (currently: stop spoofing).
 * Registered as an explicit-component receiver (not exported).
 */
@AndroidEntryPoint
class MockControlReceiver : BroadcastReceiver() {

    @Inject lateinit var engine: MockEngine

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_STOP -> engine.stop()
        }
    }

    companion object {
        const val ACTION_STOP = "purpl.feign.action.STOP"
    }
}
