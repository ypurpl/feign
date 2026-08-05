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
import kotlinx.coroutines.launch
import purpl.feign.MainActivity
import purpl.feign.R
import purpl.feign.core.engine.MockEngine
import purpl.feign.core.engine.MockMode
import purpl.feign.data.bookmarks.BookmarksRepository
import purpl.feign.data.settings.SettingsRepository
import purpl.feign.overlay.JoystickOverlay
import javax.inject.Inject
import kotlin.math.abs

/**
 * Foreground service that keeps mocking alive in the background, hosts a clean status
 * notification (current location, named from favourites when it matches, with a Stop
 * action), and (when enabled + granted) shows the joystick overlay — only while mocking.
 *
 * Uses foregroundServiceType=specialUse so no location runtime permission is needed.
 */
@AndroidEntryPoint
class MockForegroundService : android.app.Service() {

    @Inject lateinit var engine: MockEngine
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var overlay: JoystickOverlay
    @Inject lateinit var bookmarks: BookmarksRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayShown = false
    private var lastNotifiedText: String? = null
    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService()!!
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification("Mocking active…"),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
        observeNotification()
        observeOverlay()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        overlay.hide()
        overlayShown = false
        notificationManager.cancel(NOTIFICATION_ID)
        scope.cancel()
        super.onDestroy()
    }

    private fun observeNotification() {
        scope.launch {
            combine(engine.state, bookmarks.observeAll()) { state, favs -> state to favs }
                .collect { (state, favs) ->
                    if (state.mode == MockMode.IDLE) return@collect
                    val label = state.current?.let { p ->
                        favs.firstOrNull { abs(it.lat - p.lat) < 1e-4 && abs(it.lng - p.lng) < 1e-4 }?.label
                    }
                    val text = label ?: state.current?.let { "${it.lat}, ${it.lng}" } ?: "Mocking active…"
                    if (text != lastNotifiedText) {
                        lastNotifiedText = text
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(text))
                    }
                }
        }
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

    private fun buildNotification(text: String): Notification {
        val stopIntent = PendingIntent.getBroadcast(
            this,
            1,
            Intent(this, MockControlReceiver::class.java).setAction(MockControlReceiver.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_location)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_stop), stopIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.app_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "mock_status"
        private const val NOTIFICATION_ID = 1
    }
}
