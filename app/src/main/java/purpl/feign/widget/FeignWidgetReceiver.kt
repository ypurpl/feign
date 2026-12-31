package purpl.feign.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import purpl.feign.core.engine.MockEngine
import purpl.feign.core.engine.MockMode
import purpl.feign.data.bookmarks.BookmarksRepository
import javax.inject.Inject

/**
 * Hosts the Glance widget and keeps its snapshot (mocking state + favourites) fresh:
 * on system update, after every engine-state change and after every bookmark change —
 * each push re-renders every widget instance.
 *
 * The receiver instance exists only while the system drives it, so the collectors
 * live here and the framework hands us a [Context] via [onUpdate].
 */
@AndroidEntryPoint
class FeignWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = FeignGlanceWidget()

    @Inject lateinit var engine: MockEngine
    @Inject lateinit var bookmarks: BookmarksRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        pushSnapshot(context)
        observeSources(context)
    }

    private fun pushSnapshot(context: Context) {
        scope.launch {
            val mocking = engine.state.value.mode != MockMode.IDLE
            val favs = bookmarks.getAll().map { Triple(it.label, it.lat, it.lng) }
            FeignGlanceWidget.refreshAll(context, mocking, favs)
        }
    }

    private fun observeSources(context: Context) {
        // Engine state changes (start/stop, position) → refresh.
        scope.launch {
            engine.state.collect { pushSnapshot(context) }
        }
        // Bookmark changes → refresh.
        scope.launch {
            bookmarks.observeAll().distinctUntilChanged { old, new -> old.size == new.size }
                .collect { pushSnapshot(context) }
        }
    }
}