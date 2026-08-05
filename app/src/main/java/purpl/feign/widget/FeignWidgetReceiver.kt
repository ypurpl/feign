package purpl.feign.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import purpl.feign.core.engine.MockEngine
import purpl.feign.core.engine.MockMode
import purpl.feign.data.bookmarks.BookmarksRepository
import javax.inject.Inject

/**
 * Hosts the Glance widget. On update, it writes the current engine/bookmark snapshot
 * into Glance state so the widget can render fresh without needing network or storage.
 */
@AndroidEntryPoint
class FeignWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = FeignGlanceWidget()

    @Inject lateinit var engine: MockEngine
    @Inject lateinit var bookmarks: BookmarksRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        scope.launch {
            val mocking = engine.state.value.mode != MockMode.IDLE
            val favs = bookmarks.getAll().map { Triple(it.label, it.lat, it.lng) }
            val manager = GlanceAppWidgetManager(context)
            manager.getGlanceIds(FeignGlanceWidget::class.java).forEach { id ->
                FeignGlanceWidget().updateSnapshot(context, id, mocking, favs)
            }
        }
    }
}
