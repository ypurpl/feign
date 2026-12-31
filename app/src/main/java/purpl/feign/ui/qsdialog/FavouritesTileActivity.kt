package purpl.feign.ui.qsdialog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import purpl.feign.data.settings.SettingsRepository
import purpl.feign.data.settings.ThemeMode
import purpl.feign.ui.components.formatLatLon
import purpl.feign.ui.theme.FeignTheme
import javax.inject.Inject

/**
 * Hold-the-tile popup: full opaque surface (no app behind it), Material 3 Expressive
 * styled. Last-used on top (highlighted), then every favourite. Tap = set + start.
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
                Surface(
                    modifier = Modifier.padding(16.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    var bookmarks by remember { mutableStateOf<List<Bookmark>>(emptyList()) }
                    var lastUsed by remember { mutableStateOf<GeoPoint?>(null) }

                    LaunchedEffect(Unit) {
                        bookmarks = repository.getAll()
                        val prefs = settingsRepository.settings.first()
                        if (prefs.lastLat != null && prefs.lastLng != null) {
                            lastUsed = GeoPoint(prefs.lastLat!!, prefs.lastLng!!)
                        }
                    }

                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Favourites",
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )

                        lastUsed?.let { p ->
                            FavouriteRow(
                                title = "Last used",
                                subtitle = formatLatLon(p),
                                highlighted = true,
                            ) {
                                engine.startFixed(p)
                                finish()
                            }
                        }

                        bookmarks.forEach { b ->
                            FavouriteRow(title = b.label, subtitle = formatLatLon(GeoPoint(b.lat, b.lng))) {
                                engine.startFixed(GeoPoint(b.lat, b.lng))
                                finish()
                            }
                        }

                        if (bookmarks.isEmpty() && lastUsed == null) {
                            Text("No favourites yet.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavouriteRow(title: String, subtitle: String, highlighted: Boolean = false, onClick: () -> Unit) {
    ListItem(
        leadingContent = {
            Icon(
                Icons.Rounded.Place,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.primary,
            )
        },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodySmall) },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    )
}