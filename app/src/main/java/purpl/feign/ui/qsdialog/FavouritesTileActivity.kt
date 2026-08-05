package purpl.feign.ui.qsdialog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dagger.hilt.android.AndroidEntryPoint
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.bookmarks.BookmarksRepository
import purpl.feign.core.engine.MockEngine
import purpl.feign.data.model.GeoPoint
import purpl.feign.data.settings.AppSettings
import purpl.feign.ui.theme.FeignTheme
import javax.inject.Inject

/**
 * The "hold the mock-location tile → menu": a dialog listing favourites.
 * Tap = set as fixed position and start mocking immediately.
 */
@AndroidEntryPoint
class FavouritesTileActivity : ComponentActivity() {

    @Inject lateinit var engine: MockEngine
    @Inject lateinit var repository: BookmarksRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FeignTheme(AppSettings()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    var bookmarks by remember { mutableStateOf<List<Bookmark>>(emptyList()) }
                    LaunchedEffect(Unit) { bookmarks = repository.getAll() }
                    if (bookmarks.isEmpty()) {
                        Column(Modifier.padding(24.dp)) {
                            Text("No favourites yet", style = MaterialTheme.typography.titleLarge)
                            Text("Add favourites in the app to use them from here.")
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(bookmarks, key = { it.id }) { b ->
                                FavouriteRow(b) {
                                    engine.startFixed(GeoPoint(b.lat, b.lng))
                                    finish()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavouriteRow(b: Bookmark, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp)
    ) {
        Text(b.label, style = MaterialTheme.typography.titleMedium)
        Text("${b.lat}, ${b.lng}", style = MaterialTheme.typography.bodySmall)
    }
}
