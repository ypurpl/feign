package purpl.feign.ui.trip

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import purpl.feign.core.engine.MockMode
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.model.GeoPoint
import purpl.feign.ui.AppViewModel
import purpl.feign.ui.components.LatLonField
import purpl.feign.ui.components.formatLatLon
import purpl.feign.ui.components.parseLatLon

/** Trip endpoints: current position, custom coordinates, or a favourite. */
private sealed interface TripEndpoint {
    data object Current : TripEndpoint
    data class Custom(val raw: String) : TripEndpoint
    data class BookmarkPoint(val id: Long, val label: String, val lat: Double, val lng: Double) : TripEndpoint

    fun resolve(current: GeoPoint?): GeoPoint? = when (this) {
        Current -> current
        is Custom -> parseLatLon(raw)
        is BookmarkPoint -> GeoPoint(lat, lng)
    }
}

/** Parses a persisted endpoint ("current" | "id:<n>" | raw "lat, lon"). */
private fun parsePersisted(raw: String, bookmarks: List<Bookmark>): TripEndpoint {
    if (raw == "current") return TripEndpoint.Current
    if (raw.startsWith("id:")) {
        val id = raw.removePrefix("id:").toLongOrNull()
        bookmarks.firstOrNull { it.id == id }?.let {
            return TripEndpoint.BookmarkPoint(it.id, it.label, it.lat, it.lng)
        }
    }
    return TripEndpoint.Custom(raw)
}

/** Serializes an endpoint for persistence. */
private fun persistRaw(endpoint: TripEndpoint?): String? = when (endpoint) {
    TripEndpoint.Current -> "current"
    is TripEndpoint.Custom -> endpoint.raw
    is TripEndpoint.BookmarkPoint -> "id:${endpoint.id}"
    null -> null
}

@Composable
fun TripScreen(viewModel: AppViewModel) {
    val state by viewModel.engineState.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val current by remember(state.current) { mutableStateOf(state.current) }

    var start by remember { mutableStateOf<TripEndpoint?>(null) }
    var end by remember { mutableStateOf<TripEndpoint?>(null) }
    var durationSec by remember { mutableStateOf("60") }

    // Restore persisted endpoints once; re-resolve bookmark ids whenever favourites change.
    LaunchedEffect(Unit) {
        val prefs = viewModel.settings.first()
        start = prefs.tripStart?.let { parsePersisted(it, bookmarks) }
        end = prefs.tripEnd?.let { parsePersisted(it, bookmarks) }
        durationSec = prefs.tripDurationSec.toString()
    }
    LaunchedEffect(bookmarks) {
        start = (start as? TripEndpoint.BookmarkPoint)?.let { ep ->
            bookmarks.firstOrNull { it.id == ep.id }?.let { TripEndpoint.BookmarkPoint(it.id, it.label, it.lat, it.lng) } ?: ep
        }
        end = (end as? TripEndpoint.BookmarkPoint)?.let { ep ->
            bookmarks.firstOrNull { it.id == ep.id }?.let { TripEndpoint.BookmarkPoint(it.id, it.label, it.lat, it.lng) } ?: ep
        }
    }

    val startPoint = start?.resolve(current)
    val endPoint = end?.resolve(current)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        val trip = state.trip
        if (state.mode == MockMode.TRIP && trip != null) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                    Text("Trip running — ${(trip.progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { trip.progress }, modifier = Modifier.fillMaxWidth())
                    Text("${formatLatLon(trip.start)} → ${formatLatLon(trip.end)}", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { if (trip.pausedAtMs == null) viewModel.pauseTrip() else viewModel.resumeTrip() }) {
                            Text(if (trip.pausedAtMs == null) "Pause" else "Resume")
                        }
                        OutlinedButton(onClick = { viewModel.stopTrip() }) { Text("Stop") }
                    }
                }
            }
        }

        Text("Trip simulation", style = MaterialTheme.typography.titleLarge)

        Text("Start point", style = MaterialTheme.typography.titleMedium)
        PointPicker(
            selected = start,
            bookmarks = bookmarks,
            hasCurrent = current != null,
            onSelect = { picked ->
                start = picked
                if (picked !is TripEndpoint.Custom) persistEndpoint(viewModel, picked, startKey = true)
            },
        )
        if (start is TripEndpoint.Custom) {
            LatLonField(
                (start as TripEndpoint.Custom).raw,
                { raw ->
                    start = TripEndpoint.Custom(raw)
                    viewModel.persistTripStart(raw)
                },
                label = "Start (LAT, LON)",
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Text("End point", style = MaterialTheme.typography.titleMedium)
        PointPicker(
            selected = end,
            bookmarks = bookmarks,
            hasCurrent = current != null,
            onSelect = { picked ->
                end = picked
                if (picked !is TripEndpoint.Custom) persistEndpoint(viewModel, picked, startKey = false)
            },
        )
        if (end is TripEndpoint.Custom) {
            LatLonField(
                (end as TripEndpoint.Custom).raw,
                { raw ->
                    end = TripEndpoint.Custom(raw)
                    viewModel.persistTripEnd(raw)
                },
                label = "End (LAT, LON)",
                modifier = Modifier.fillMaxWidth(),
            )
        }

        OutlinedTextField(
            value = durationSec,
            onValueChange = { durationSec = it.filter { c -> c.isDigit() }; viewModel.persistTripDuration(durationSec) },
            label = { Text("Duration (seconds)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = {
                val s = startPoint; val e = endPoint
                if (s != null && e != null) viewModel.startTrip(s, e, durationSec.toIntOrNull() ?: 60)
            },
            enabled = startPoint != null && endPoint != null,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Start trip") }

        if (startPoint == null || endPoint == null) {
            Text(
                tripError(startPoint != null, endPoint != null, start, end),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun persistEndpoint(viewModel: AppViewModel, endpoint: TripEndpoint, startKey: Boolean) {
    val raw = persistRaw(endpoint) ?: return
    if (startKey) viewModel.persistTripStart(raw) else viewModel.persistTripEnd(raw)
}

@Composable
private fun tripError(startOk: Boolean, endOk: Boolean, start: TripEndpoint?, end: TripEndpoint?): String = when {
    !startOk && !endOk -> "Pick start and end points"
    !startOk -> if (start == TripEndpoint.Current) "No current position"
        else if (start is TripEndpoint.Custom) "Invalid start coords" else "Pick a start"
    else -> if (end == TripEndpoint.Current) "No current position"
        else if (end is TripEndpoint.Custom) "Invalid end coords" else "Pick an end"
}

/** Field trigger + radio dialog listing current position, custom entry, and every favourite. */
@Composable
private fun PointPicker(
    selected: TripEndpoint?,
    bookmarks: List<Bookmark>,
    hasCurrent: Boolean,
    onSelect: (TripEndpoint) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val shown = when (selected) {
        TripEndpoint.Current -> if (hasCurrent) "Current position" else "Current (unmocked) position"
        is TripEndpoint.Custom -> "Custom — ${selected.raw.ifBlank { "enter coordinates" }}"
        is TripEndpoint.BookmarkPoint -> selected.label
        null -> "Not selected"
    }
    OutlinedTextField(
        value = shown,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        label = { Text("Point") },
        trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
        modifier = Modifier.fillMaxWidth().clickable { open = true },
    )
    if (open) {
        val options = buildList {
            add((if (hasCurrent) "Current position" else "Current (unmocked) position") to (TripEndpoint.Current as TripEndpoint))
            add("Custom coordinates" to (TripEndpoint.Custom("") as TripEndpoint))
            bookmarks.forEach { add(it.label to (TripEndpoint.BookmarkPoint(it.id, it.label, it.lat, it.lng) as TripEndpoint)) }
        }
        val selectedOption: TripEndpoint? = options.firstOrNull { (_, option) -> sameEndpoint(option, selected) }?.second
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Pick point") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    options.forEach { (label, option) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(option)
                                    if (option !is TripEndpoint.Custom) open = false
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = option == selectedOption,
                                onClick = null,
                            )
                            Text(label, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
        )
    }
}

/**
 * Radio-row equality: two different favourites could share coordinates, and a
 * freshly-built Custom("") must still match the live custom state so its radio
 * shows checked.
 */
private fun sameEndpoint(a: TripEndpoint, b: TripEndpoint?): Boolean = when {
    b == null -> false
    a is TripEndpoint.Current && b is TripEndpoint.Current -> true
    a is TripEndpoint.Custom && b is TripEndpoint.Custom -> true
    a is TripEndpoint.BookmarkPoint && b is TripEndpoint.BookmarkPoint -> a.id == b.id
    else -> false
}