package purpl.feign.ui.qsdialog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import purpl.feign.core.engine.MockEngine
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.bookmarks.BookmarksRepository
import purpl.feign.data.model.GeoPoint
import purpl.feign.data.settings.ThemeMode
import purpl.feign.data.settings.SettingsRepository
import purpl.feign.ui.theme.FeignTheme
import javax.inject.Inject

/**
 * The "hold the mock-location tile → menu": a compact dialog with the last-used
 * position on top, then the top 3 favourites (+ "show more"). Tap = set + start.
 */
@AndroidEntryPoint
class FavouritesTileActivity : ComponentActivity() {

    @Inject lateinit var engine: MockEngine
    @Inject lateinit var repository: BookmarksRepository
    @Inject lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FeignTheme(ThemeMode.SYSTEM) {
                Surface {
                    var bookmarks by remember { mutableStateOf<List<Bookmark>>(emptyList()) }
                    var lastUsed by remember { mutableStateOf<GeoPoint?>(null) }
                    var expanded by remember { mutableStateOf(false) }

                    LaunchedEffect(Unit) {
                        bookmarks = repository.getAll()
                        val prefs = settingsRepository.settings.first()
                        if (prefs.lastLat != null && prefs.lastLng != null) {
                            lastUsed = GeoPoint(prefs.lastLat!!, prefs.lastLng!!)
                        }
                    }

                    Column(
                        Modifier.fillMaxWidth().wrapContentHeight().verticalScroll(rememberScrollState()).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        lastUsed?.let { p ->
                            MenuRow("Last used", "${p.lat}, ${p.lng}", highlight = true) {
                                engine.startFixed(p); finish()
                            }
                        }
                        val visible = if (expanded) bookmarks else bookmarks.take(3)
                        visible.forEach { b ->
                            MenuRow(b.label, "${b.lat}, ${b.lng}") {
                                engine.startFixed(GeoPoint(b.lat, b.lng)); finish()
                            }
                        }
                        if (bookmarks.size > 3) {
                            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (expanded) "Show less" else "Show more (${bookmarks.size})")
                            }
                        } else if (bookmarks.isEmpty() && lastUsed == null) {
                            Text("No favourites or history yet.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(title: String, subtitle: String, highlight: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .then(if (highlight) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodySmall)
    }
    HorizontalDivider()
}
