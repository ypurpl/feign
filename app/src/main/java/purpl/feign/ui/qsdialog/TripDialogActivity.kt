package purpl.feign.ui.qsdialog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import purpl.feign.core.engine.MockEngine
import purpl.feign.core.engine.MockMode
import purpl.feign.core.engine.TripInfo
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.bookmarks.BookmarksRepository
import purpl.feign.data.model.GeoPoint
import purpl.feign.data.settings.PaletteMode
import purpl.feign.data.settings.SettingsRepository
import purpl.feign.data.settings.ThemeMode
import purpl.feign.ui.components.LongPressTooltip
import purpl.feign.ui.icons.FeignIcons
import purpl.feign.ui.icons.vector
import purpl.feign.ui.theme.FeignTheme
import javax.inject.Inject

/**
 * The trip tile's dialog: an Expressive card to pick start/end favourites + duration
 * and start, or control a running trip (progress, pause/resume, stop). Own task and
 * transparent window theme (manifest); the card is the whole surface.
 */
@AndroidEntryPoint
class TripDialogActivity : ComponentActivity() {

    @Inject lateinit var engine: MockEngine
    @Inject lateinit var repository: BookmarksRepository
    @Inject lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var palette by remember { mutableStateOf(PaletteMode.DYNAMIC) }
            var loaded by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                palette = settingsRepository.settings.first().palette
                loaded = true
            }

            FeignTheme(ThemeMode.SYSTEM, palette) {
                if (loaded) TripDialogContent(engine, repository, onClose = { finish() })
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

    val trip = state.trip
    val running = state.mode == MockMode.TRIP && trip != null

    Surface(
        modifier = Modifier.widthIn(max = 480.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .background(
                            if (running) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        FeignIcons.Route.vector(),
                        contentDescription = null,
                        tint = if (running) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("Mock trip", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (running) "Trip in progress" else "Pick two places and go",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LongPressTooltip("Close") {
                    FilledTonalIconButton(onClick = onClose) {
                        Icon(FeignIcons.Close.vector(), contentDescription = "Close")
                    }
                }
            }

            if (running) {
                TripRunningContent(trip, engine)
            } else {
                EndpointPicker("Start", bookmarks, selected = startIndex) { startIndex = it }
                EndpointPicker("End", bookmarks, selected = endIndex) { endIndex = it }

                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it.filter { c -> c.isDigit() } },
                    label = { Text("Duration (seconds)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        val s = bookmarks.getOrNull(startIndex)
                        val e = bookmarks.getOrNull(endIndex)
                        if (s != null && e != null) {
                            engine.startTrip(
                                GeoPoint(s.lat, s.lng),
                                GeoPoint(e.lat, e.lng),
                                duration.toIntOrNull() ?: 60,
                            )
                        }
                    },
                    enabled = bookmarks.getOrNull(startIndex) != null &&
                        bookmarks.getOrNull(endIndex) != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    Icon(FeignIcons.Route.vector(), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start trip", style = MaterialTheme.typography.titleMedium)
                }

                Text(
                    "Tip: long-press the tile to return here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Progress readout + pause/resume/stop controls for a trip in flight. */
@Composable
private fun TripRunningContent(trip: TripInfo, engine: MockEngine) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (trip.pausedAtMs != null) "Paused — ${(trip.progress * 100).toInt()}%"
            else "Running — ${(trip.progress * 100).toInt()}%",
            style = MaterialTheme.typography.titleMedium,
        )
        LinearProgressIndicator(
            progress = { trip.progress },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "${trip.start} → ${trip.end}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { if (trip.pausedAtMs == null) engine.pauseTrip() else engine.resumeTrip() },
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    if (trip.pausedAtMs == null) FeignIcons.Pause.vector() else FeignIcons.PlayArrow.vector(),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(if (trip.pausedAtMs == null) "Pause" else "Resume")
            }
            OutlinedButton(
                onClick = { engine.stopTrip() },
                modifier = Modifier.weight(1f),
            ) {
                Icon(FeignIcons.Stop.vector(), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Stop")
            }
        }
    }
}

/**
 * One endpoint picker: labelled list of favourites as selectable rows —
 * one tap selects, the list stays open, selection shows as a filled row + check.
 */
@Composable
private fun EndpointPicker(
    title: String,
    bookmarks: List<Bookmark>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
        if (bookmarks.isEmpty()) {
            Text(
                "No favourites yet — add some in the app.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        bookmarks.forEachIndexed { i, b ->
            val isSelected = i == selected
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(i) },
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            FeignIcons.Place.vector(),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        b.label,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isSelected) {
                        Icon(
                            FeignIcons.Check.vector(),
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}