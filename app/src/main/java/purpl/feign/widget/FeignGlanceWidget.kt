package purpl.feign.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.Text
import org.json.JSONArray
import purpl.feign.MainActivity

/**
 * Responsive homescreen widget (Glance): compact = start/stop button; resized large
 * = button + a favourites rail. v1: taps open the app (robust, no reflection/params).
 * Toggles/favourite one-taps are a follow-up once the base build is green.
 */
class FeignGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode =
        SizeMode.Responsive(setOf(DpSize(120.dp, 40.dp), DpSize(400.dp, 160.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { WidgetContent() }
    }

    companion object {
        val KEY_MOCKING = stringPreferencesKey("mocking")
        val KEY_FAVS = stringPreferencesKey("favourites")

        suspend fun updateSnapshot(
            context: Context,
            id: GlanceId,
            mocking: Boolean,
            favs: List<Triple<String, Double, Double>>,
        ) {
            updateAppWidgetState(context, id) { prefs ->
                prefs[KEY_MOCKING] = mocking.toString()
                prefs[KEY_FAVS] = JSONArray().apply {
                    favs.forEach { (label, lat, lng) -> put(JSONArray().put(label).put(lat).put(lng)) }
                }.toString()
            }
        }
    }
}

@Composable
private fun WidgetContent() {
    val prefs = currentState<Preferences>()
    val mocking = prefs[FeignGlanceWidget.KEY_MOCKING]?.toBoolean() ?: false
    val favs = decodeFavs(prefs[FeignGlanceWidget.KEY_FAVS])
    val large = LocalSize.current.width > 220.dp

    val appContext = LocalContext.current
    val openApp = actionStartActivity(Intent(appContext, MainActivity::class.java))

    Column(GlanceModifier.fillMaxSize().padding(4.dp)) {
        Box(
            GlanceModifier.fillMaxWidth().height(56.dp).clickable(openApp),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (mocking) "Stop spoof" else "Start spoof")
        }
        if (large) {
            Row(GlanceModifier.fillMaxWidth()) {
                Column(GlanceModifier.fillMaxWidth().width(120.dp)) { Text("Favourites") }
                Column(GlanceModifier.fillMaxWidth()) {
                    favs.take(3).forEach { (label, _, _) ->
                        Text(label, GlanceModifier.clickable(openApp))
                    }
                }
            }
        }
    }
}

private fun decodeFavs(json: String?): List<Triple<String, Double, Double>> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.getJSONArray(i)
                add(Triple(item.getString(0), item.getDouble(1), item.getDouble(2)))
            }
        }
    }.getOrDefault(emptyList())
}
