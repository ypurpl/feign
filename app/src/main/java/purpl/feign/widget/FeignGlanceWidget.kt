package purpl.feign.widget

import android.content.Context
import android.content.Intent
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.background
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import org.json.JSONArray
import purpl.feign.MainActivity
import purpl.feign.ui.icons.FeignIconRes

/**
 * Responsive homescreen widget (Glance 1.2), Expressive-styled: a large circular
 * start/stop button (primaryContainer while mocking, surfaceContainerHighest when
 * idle) with a status label; resized large adds a rail of the first three favourites.
 * Every tap opens the app (robust, no deep-link params).
 *
 * The snapshot (mocking state + favourites) is written into Glance preferences by
 * [FeignWidgetReceiver], which refreshes it on widget updates and after engine or
 * bookmark changes.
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

        /** Pushes a fresh snapshot to every widget instance and re-renders them. */
        suspend fun refreshAll(context: Context, mocking: Boolean, favs: List<Triple<String, Double, Double>>) {
            val widget = FeignGlanceWidget()
            androidx.glance.appwidget.GlanceAppWidgetManager(context)
                .getGlanceIds(FeignGlanceWidget::class.java)
                .forEach { id -> updateSnapshot(context, id, mocking, favs) }
            widget.updateAll(context)
        }
    }
}

/**
 * M3 colors for the widget body. Glance renders in the widget host process, where
 * [androidx.glance.material3.MaterialTheme] is unset — so resolve the *same* dynamic
 * color scheme the app itself uses, straight from the context (Material Dynamic
 * Colors API; minSdk is 31, so every supported device provides it).
 */
private class WidgetColors(context: Context, dark: Boolean) {
    private val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    val primary = ColorProvider(scheme.primary)
    val onPrimary = ColorProvider(scheme.onPrimary)
    val primaryContainer = ColorProvider(scheme.primaryContainer)
    val onPrimaryContainer = ColorProvider(scheme.onPrimaryContainer)
    val surfaceContainerHigh = ColorProvider(scheme.surfaceContainerHigh)
    val surfaceContainerHighest = ColorProvider(scheme.surfaceContainerHighest)
    val onSurface = ColorProvider(scheme.onSurface)
    val onSurfaceVariant = ColorProvider(scheme.onSurfaceVariant)
}

@Composable
private fun WidgetContent() {
    val prefs = currentState<Preferences>()
    val mocking = prefs[FeignGlanceWidget.KEY_MOCKING]?.toBoolean() ?: false
    val favs = decodeFavs(prefs[FeignGlanceWidget.KEY_FAVS])
    val large = LocalSize.current.width > 220.dp

    val context = LocalContext.current
    val openApp = actionStartActivity(Intent(context, MainActivity::class.java))
    val colors = rememberWidgetColors(context)

    val buttonSize = if (large) 64.dp else 48.dp
    val iconSize = if (large) 34.dp else 26.dp
    val pad = if (large) 14.dp else 10.dp

    Column(GlanceModifier.fillMaxSize().padding(pad)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Start/stop button: circular, tinted icon, container color flips with state.
            Box(
                GlanceModifier
                    .size(buttonSize)
                    .cornerRadius(buttonSize)
                    .background(
                        if (mocking) colors.primaryContainer else colors.surfaceContainerHighest,
                    )
                    .clickable(openApp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    ImageProvider(
                        if (mocking) FeignIconRes.GpsFixed.res else FeignIconRes.GpsOff.res,
                    ),
                    contentDescription = null,
                    modifier = GlanceModifier.size(iconSize),
                    colorFilter = ColorFilter.tint(
                        if (mocking) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    ),
                )
            }
            Spacer(GlanceModifier.width(12.dp))
            Column {
                Text(
                    "Feign",
                    style = TextStyle(
                        color = colors.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (large) 18.sp else 15.sp,
                    ),
                )
                Text(
                    if (mocking) "Mocking — tap to open" else "Tap to open Feign",
                    style = TextStyle(
                        color = colors.onSurfaceVariant,
                        fontSize = if (large) 13.sp else 11.sp,
                    ),
                    maxLines = 1,
                )
            }
        }

        if (large) {
            Spacer(GlanceModifier.height(12.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                favs.take(3).forEachIndexed { i, (label, _, _) ->
                    if (i > 0) Spacer(GlanceModifier.width(8.dp))
                    Box(
                        GlanceModifier
                            .defaultWeight()
                            .background(colors.surfaceContainerHigh)
                            .cornerRadius(18.dp)
                            .clickable(openApp)
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            style = TextStyle(color = colors.onSurface, fontSize = 13.sp),
                            maxLines = 1,
                        )
                    }
                }
                if (favs.isEmpty()) {
                    Text(
                        "No favourites yet.",
                        style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberWidgetColors(context: Context): WidgetColors {
    val dark = isSystemDark(context)
    return remember(context, dark) { WidgetColors(context, dark) }
}

private fun isSystemDark(context: Context): Boolean =
    (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES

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