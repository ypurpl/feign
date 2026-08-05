package purpl.feign.core.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import purpl.feign.data.model.GeoPoint
import purpl.feign.geouri.GeoUri

object SystemSettingsLinks {

    /** Open the "Select mock location app" area. */
    fun openMockLocationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openAppDetails(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Request/check "Display over other apps" for the joystick overlay. */
    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** Intent for the "Display over other apps" settings screen (for result). */
    fun overlayPermissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

    fun requestOverlayPermission(context: Context) {
        overlayPermissionIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .let { runCatching { context.startActivity(it) } }
    }

    /** Open the coords in the user's preferred maps app via a geo: intent. */
    fun openInMaps(context: Context, point: GeoPoint, zoom: Double? = null) {
        val data = GeoUri(point.lat, point.lng, zoom).toGeoIntentData()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(data))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
