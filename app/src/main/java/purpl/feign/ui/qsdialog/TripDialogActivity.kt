package purpl.feign.ui.qsdialog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import purpl.feign.core.engine.MockEngine
import purpl.feign.core.engine.MockMode
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.bookmarks.BookmarksRepository
import purpl.feign.data.model.GeoPoint
import purpl.feign.data.settings.ThemeMode
import purpl.feign.ui.theme.FeignTheme
import javax.inject.Inject

/**
 * The trip tile's dialog: set endpoints + duration and start, or control a running trip.
 */
@AndroidEntryPoint
class TripDialogActivity : ComponentActivity() {

    @Inject lateinit var engine: MockEngine
    @Inject lateinit var repository: BookmarksRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FeignTheme(ThemeMode.SYSTEM) {
                Surface {
                    TripDialogContent(engine, repository, onClose = { finish() })
                }
            }
        }
    }
}

@Composable
private fun TripDialogContent(engine: MockEngine, repository: BookmarksRepository, onClose: () -> Unit) {
    val state by engine.state.collectAsStateWithLifecycle()
    var bookmarks by remember { mutableStateOf<List<Bookmark>>(emptyList()) }
    LaunchedEffect(Unit) { bookmarks = repository.getAll() }

    var startIndex by remember { mutableStateOf(-1) }
    var endIndex by remember { mutableStateOf(-1) }
    var duration by remember { mutableStateOf("60") }

    Column(Modifier.fillMaxWidth().wrapContentHeight().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Text("Mock trip", style = MaterialTheme.typography.titleLarge)

        val trip = state.trip
        if (state.mode == MockMode.TRIP && trip != null) {
            Text("Running — ${(trip.progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(progress = { trip.progress }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (trip.pausedAtMs == null) engine.pauseTrip() else engine.resumeTrip() }) {
                    Text(if (trip.pausedAtMs == null) "Pause" else "Resume")
                }
                OutlinedButton(onClick = { engine.stopTrip() }) { Text("Stop") }
            }
            return@Column
        }

        Text("Start", style = MaterialTheme.typography.titleMedium)
        ChoiceRow(bookmarks, startIndex) { startIndex = it }
        Text("End", style = MaterialTheme.typography.titleMedium)
        ChoiceRow(bookmarks, endIndex) { endIndex = it }
        OutlinedTextField(
            value = duration, onValueChange = { duration = it.filter { c -> c.isDigit() } },
            label = { Text("Duration (seconds)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Button(
            onClick = {
                val s = bookmarks.getOrNull(startIndex); val e = bookmarks.getOrNull(endIndex)
                if (s != null && e != null) engine.startTrip(GeoPoint(s.lat, s.lng), GeoPoint(e.lat, e.lng), duration.toIntOrNull() ?: 60)
            },
            enabled = bookmarks.getOrNull(startIndex) != null && bookmarks.getOrNull(endIndex) != null,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Start trip") }

        Row {
            Text("Tip: long-press this tile to return here.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = onClose, modifier = Modifier.weight(1f)) { Text("Close") }
        }
    }
}

@Composable
private fun ChoiceRow(bookmarks: List<Bookmark>, selected: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (bookmarks.isEmpty()) {
            Text("No favourites yet — add some in the app.", style = MaterialTheme.typography.bodySmall)
        }
        bookmarks.forEachIndexed { i, b ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(if (i == selected) "● " else "○ ")
                Text(b.label, Modifier.weight(1f))
                if (i != selected) {
                    OutlinedButton(onClick = { onSelect(i) }) { Text("Use") }
                }
            }
        }
    }
}
