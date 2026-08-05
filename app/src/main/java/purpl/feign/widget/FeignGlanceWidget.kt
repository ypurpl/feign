package purpl.feign.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionParametersOf
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.clickable
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.LocalSize
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.weight
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.DpSize
import androidx.glance.unit.dp
import androidx.glance.unit.sp
import org.json.JSONArray

/**
 * Responsive homescreen widget (Glance): compact = big start/stop button;
 * resized large = button + a favourites rail on the side.
 *
 * NOTE: Glance APIs (state, SizeMode, actions) evolve quickly — verify against the
 * pinned androidx.glance version when this is built.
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

@androidx.compose.runtime.Composable
private fun WidgetContent() {
    val prefs = currentState<Preferences>()
    val mocking = prefs[FeignGlanceWidget.KEY_MOCKING]?.toBoolean() ?: false
    val favs = decodeFavs(prefs[FeignGlanceWidget.KEY_FAVS])
    val large = LocalSize.current.width > 220.dp

    Box(GlanceModifier.fillMaxSize().padding(4.dp), contentAlignment = Alignment.TopStart) {
        if (large) {
            Row(GlanceModifier.fillMaxSize()) {
                StartStopButton(mocking, GlanceModifier.weight(3f))
                Column(GlanceModifier.fillMaxSize().weight(2f)) {
                    Text("Favourites", style = TextStyle(fontWeight = FontWeight.Bold))
                    favs.take(3).forEach { (label, lat, lng) ->
                        Text(
                            label,
                            style = TextStyle(fontSize = 12.sp),
                            modifier = GlanceModifier.clickable(
                                action = actionRunCallback<FeignWidgetActionReceiver>(
                                    actionParametersOf("cmd" to "start", "lat" to lat.toString(), "lng" to lng.toString())
                                )
                            ),
                        )
                    }
                }
            }
        } else {
            StartStopButton(mocking, GlanceModifier.fillMaxWidth())
        }
    }
}

@androidx.compose.runtime.Composable
private fun StartStopButton(mocking: Boolean, modifier: GlanceModifier) {
    Box(
        modifier.fillMaxWidth().padding(2.dp).clickable(
            action = actionRunCallback<FeignWidgetActionReceiver>(actionParametersOf("cmd" to "toggle"))
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (mocking) "■ Stop" else "● Start",
            style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp),
        )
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
