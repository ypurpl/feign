package purpl.feign.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.getSystemService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import purpl.feign.MainActivity
import purpl.feign.R
import purpl.feign.core.engine.MockEngine
import purpl.feign.core.engine.MockMode
import purpl.feign.data.settings.SettingsRepository
import purpl.feign.overlay.JoystickOverlay
import javax.inject.Inject

/**
 * Foreground service that keeps mocking alive in the background, hosts the persistent
 * status notification, and (when enabled + permission granted) shows the joystick
 * overlay — which is only visible while mocking is active, per the product spec.
 *
 * Uses foregroundServiceType=specialUse so no location runtime permission is needed
 * (mocking is developer-gated).
 */
@AndroidEntryPoint
class MockForegroundService : android.app.Service() {

    @Inject lateinit var engine: MockEngine
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var overlay: JoystickOverlay

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayShown = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildForegroundNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
        observeOverlay()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        overlay.hide()
        overlayShown = false
        scope.cancel()
        super.onDestroy()
    }

    private fun observeOverlay() {
        scope.launch {
            combine(engine.state, settings.settings) { state, prefs -> state to prefs }
                .collect { (state, prefs) ->
                    val shouldShow = state.mode != MockMode.IDLE &&
                        prefs.joystickEnabled &&
                        overlay.hasPermission()
                    if (shouldShow && !overlayShown) {
                        overlay.show()
                        overlayShown = true
                    } else if (!shouldShow && overlayShown) {
                        overlay.hide()
                        overlayShown = false
                    }
                }
        }
    }

    private fun buildForegroundNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_location)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.app_tagline))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.app_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService<NotificationManager>()?.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "mock_status"
        private const val NOTIFICATION_ID = 1
    }
}
