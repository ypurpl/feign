@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package purpl.feign.ui.trip

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import kotlinx.coroutines.flow.first
import purpl.feign.core.engine.MockMode
import purpl.feign.core.engine.TripInfo
import purpl.feign.core.util.GeoMath
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.model.GeoPoint
import purpl.feign.ui.AppViewModel
import purpl.feign.ui.components.ExpressivePickerField
import purpl.feign.ui.components.LatLonField
import purpl.feign.ui.components.LongPressTooltip
import purpl.feign.ui.components.SectionHeader
import purpl.feign.ui.components.formatLatLon
import purpl.feign.ui.components.parseLatLon
import purpl.feign.ui.components.rememberConfirmHaptic
import purpl.feign.ui.components.rememberTapHaptic
import purpl.feign.ui.icons.FeignIcons
import purpl.feign.ui.icons.vector
import kotlin.math.abs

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

/**
 * Trip: simulate a route between two points.
 *
 * 1. **Hero** — while a trip runs: progress, wavy indicator, elapsed/remaining
 *    time, endpoint chips and pause/stop controls.
 * 2. **Setup** — start/end point pickers, custom coordinate fields, duration,
 *    distance/speed readout and the big start button.
 */
@Composable
fun TripScreen(viewModel: AppViewModel) {
    val state by viewModel.engineState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val current by remember(state.current) { mutableStateOf(state.current) }
    val tapHaptic = rememberTapHaptic(settings.hapticsEnabled)
    val confirmHaptic = rememberConfirmHaptic(settings.hapticsEnabled)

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

    // Favourite labels for the running trip's endpoints (for the hero subtitle).
    val routeLabel = remember(state.trip, bookmarks) {
        val trip = state.trip ?: return@remember null
        fun labelFor(p: GeoPoint) = bookmarks.firstOrNull {
            abs(it.lat - p.lat) < 1e-6 && abs(it.lng - p.lng) < 1e-6
        }?.label
        val from = labelFor(trip.start)
        val to = labelFor(trip.end)
        when {
            from != null && to != null -> "$from → $to"
            from != null -> from
            to != null -> to
            else -> null
        }
    }

    val pickerOptions = remember(bookmarks, current != null) {
        buildList<Pair<String, TripEndpoint>> {
            add(
                (if (current != null) "Current position" else "Current (unmocked) position") to
                    TripEndpoint.Current,
            )
            add("Custom coordinates" to TripEndpoint.Custom(""))
            bookmarks.forEach {
                add(it.label to (TripEndpoint.BookmarkPoint(it.id, it.label, it.lat, it.lng) as TripEndpoint))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val trip = state.trip
        if (state.mode == MockMode.TRIP && trip != null) {
            TripRunningCard(
                trip = trip,
                routeLabel = routeLabel,
                onPauseResume = {
                    tapHaptic()
                    if (trip.pausedAtMs == null) viewModel.pauseTrip() else viewModel.resumeTrip()
                },
                onStop = {
                    confirmHaptic()
                    viewModel.stopTrip()
                },
            )
        } else {
            IdleHeroCard()
        }

        // ---- Setup card ----
        Card(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = "Trip", icon = FeignIcons.Route)

                val startEndpoint = start
                ExpressivePickerField(
                    label = "Start point",
                    value = when (startEndpoint) {
                        TripEndpoint.Current ->
                            if (current != null) "Current position" else "Current (unmocked) position"
                        is TripEndpoint.Custom -> "Custom — ${startEndpoint.raw.ifBlank { "enter coordinates" }}"
                        is TripEndpoint.BookmarkPoint -> startEndpoint.label
                        null -> "Not selected"
                    },
                    options = pickerOptions,
                    selected = { option -> sameEndpoint(option, start) },
                    onSelect = { picked ->
                        tapHaptic()
                        start = picked
                        if (picked !is TripEndpoint.Custom) persistEndpoint(viewModel, picked, startKey = true)
                    },
                    modifier = Modifier.fillMaxWidth(),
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

                val endEndpoint = end
                ExpressivePickerField(
                    label = "End point",
                    value = when (endEndpoint) {
                        TripEndpoint.Current ->
                            if (current != null) "Current position" else "Current (unmocked) position"
                        is TripEndpoint.Custom -> "Custom — ${endEndpoint.raw.ifBlank { "enter coordinates" }}"
                        is TripEndpoint.BookmarkPoint -> endEndpoint.label
                        null -> "Not selected"
                    },
                    options = pickerOptions,
                    selected = { option -> sameEndpoint(option, end) },
                    onSelect = { picked ->
                        tapHaptic()
                        end = picked
                        if (picked !is TripEndpoint.Custom) persistEndpoint(viewModel, picked, startKey = false)
                    },
                    modifier = Modifier.fillMaxWidth(),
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

                if (startPoint != null && endPoint != null) {
                    val meters = GeoMath.distanceMeters(startPoint, endPoint)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(
                            onClick = {},
                            modifier = Modifier.weight(1f),
                            label = {
                                Text(
                                    GeoMath.formatDistance(meters),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    FeignIcons.Straighten.vector(),
                                    contentDescription = null,
                                    modifier = Modifier.size(AssistChipDefaults.IconSize),
                                )
                            },
                        )
                        AssistChip(
                            onClick = {},
                            modifier = Modifier.weight(1f),
                            label = {
                                Text(
                                    GeoMath.formatSpeed(meters, durationSec.toIntOrNull() ?: 60),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    FeignIcons.Speed.vector(),
                                    contentDescription = null,
                                    modifier = Modifier.size(AssistChipDefaults.IconSize),
                                )
                            },
                        )
                    }
                }

                Button(
                    onClick = {
                        val s = startPoint
                        val e = endPoint
                        if (s != null && e != null) {
                            confirmHaptic()
                            viewModel.requestNotifIfNeeded {
                                viewModel.startTrip(s, e, durationSec.toIntOrNull() ?: 60)
                            }
                        }
                    },
                    enabled = startPoint != null && endPoint != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    Icon(FeignIcons.PlayArrow.vector(), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start trip", style = MaterialTheme.typography.titleMedium)
                }

                if (startPoint == null || endPoint == null) {
                    Text(
                        tripError(startPoint != null, endPoint != null, start, end),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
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

/**
 * Radio/picker equality: two different favourites could share coordinates, and a
 * freshly-built Custom("") must still match the live custom state.
 */
private fun sameEndpoint(a: TripEndpoint, b: TripEndpoint?): Boolean = when {
    b == null -> false
    a is TripEndpoint.Current && b is TripEndpoint.Current -> true
    a is TripEndpoint.Custom && b is TripEndpoint.Custom -> true
    a is TripEndpoint.BookmarkPoint && b is TripEndpoint.BookmarkPoint -> a.id == b.id
    else -> false
}

/** "m:ss" clock, minutes unbounded. */
private fun formatClock(ms: Long): String {
    val totalSec = ms / 1000
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

// ---- Idle hero ----

@Composable
private fun IdleHeroCard() {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    FeignIcons.Navigation.vector(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Simulate a route",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    "Pick a start and an end point — current position, custom coordinates, or a saved favourite — and Feign walks the route for you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---- Running hero ----

@Composable
private fun TripRunningCard(
    trip: TripInfo,
    routeLabel: String?,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        FeignIcons.Navigation.vector(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Trip in progress",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    routeLabel?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${(trip.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f),
                    )
                    val remainingMs = (trip.durationSec * 1000L - trip.elapsedMs).coerceAtLeast(0)
                    Text(
                        "${formatClock(remainingMs)} left · ${formatClock(trip.elapsedMs)} elapsed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LinearWavyProgressIndicator(
                    progress = { trip.progress },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = {},
                    modifier = Modifier.weight(1f),
                    label = {
                        Text(
                            formatLatLon(trip.start),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            FeignIcons.PlayArrow.vector(),
                            contentDescription = null,
                            modifier = Modifier.size(AssistChipDefaults.IconSize),
                        )
                    },
                )
                AssistChip(
                    onClick = {},
                    modifier = Modifier.weight(1f),
                    label = {
                        Text(
                            formatLatLon(trip.end),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            FeignIcons.Flag.vector(),
                            contentDescription = null,
                            modifier = Modifier.size(AssistChipDefaults.IconSize),
                        )
                    },
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onPauseResume,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(
                        if (trip.pausedAtMs == null) FeignIcons.Pause.vector() else FeignIcons.PlayArrow.vector(),
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (trip.pausedAtMs == null) "Pause" else "Resume",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                LongPressTooltip("Stop trip") {
                    FilledTonalIconButton(onClick = onStop) {
                        Icon(FeignIcons.Stop.vector(), contentDescription = "Stop trip")
                    }
                }
            }
        }
    }
}