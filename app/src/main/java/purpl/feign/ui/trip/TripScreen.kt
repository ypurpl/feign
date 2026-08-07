package purpl.feign.ui.trip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import purpl.feign.core.engine.MockMode
import purpl.feign.data.model.GeoPoint
import purpl.feign.ui.AppViewModel
import purpl.feign.ui.components.LatLonField
import purpl.feign.ui.components.parseLatLon

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripScreen(viewModel: AppViewModel) {
    val state by viewModel.engineState.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val current by remember(state.current) { mutableStateOf(state.current) }

    var startChoice by remember { mutableStateOf("current") }
    var endChoice by remember { mutableStateOf("") }
    var startCustom by remember { mutableStateOf("") }
    var endCustom by remember { mutableStateOf("") }
    var durationSec by remember { mutableStateOf("60") }

    LaunchedEffect(Unit) {
        val prefs = viewModel.settings.first()
        prefs.tripStart?.let { startCustom = it; startChoice = "custom" }
        prefs.tripEnd?.let { endCustom = it; endChoice = "custom" }
        durationSec = prefs.tripDurationSec.toString()
    }

    val startPoint: GeoPoint? = remember(startChoice, startCustom) {
        when (startChoice) {
            "current" -> current
            "custom" -> parseLatLon(startCustom)
            else -> bookmarks.find { it.label == startChoice }?.let { GeoPoint(it.lat, it.lng) }
        }
    }
    val endPoint: GeoPoint? = remember(endChoice, endCustom) {
        when (endChoice) {
            "current" -> current
            "custom" -> parseLatLon(endCustom)
            else -> bookmarks.find { it.label == endChoice }?.let { GeoPoint(it.lat, it.lng) }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Text("Trip simulation", style = MaterialTheme.typography.titleLarge)

        val trip = state.trip
        if (state.mode == MockMode.TRIP && trip != null) {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                    Text("Trip running — ${(trip.progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { trip.progress }, modifier = Modifier.fillMaxWidth())
                    Text("${trip.start} → ${trip.end}", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { if (trip.pausedAtMs == null) viewModel.pauseTrip() else viewModel.resumeTrip() }) {
                            Text(if (trip.pausedAtMs == null) "Pause" else "Resume")
                        }
                        OutlinedButton(onClick = { viewModel.stopTrip() }) { Text("Stop") }
                    }
                }
            }
        }

        Text("Start point", style = MaterialTheme.typography.titleMedium)
        PointPicker(startChoice, bookmarks.map { it.label }, hasCurrent = current != null) { startChoice = it }
        if (startChoice == "custom") LatLonField(startCustom, { startCustom = it; viewModel.persistTripStart(it) }, label = "Start (LAT, LON)", modifier = Modifier.fillMaxWidth())
        Text("End point", style = MaterialTheme.typography.titleMedium)
        PointPicker(endChoice, bookmarks.map { it.label }, hasCurrent = current != null) { endChoice = it }
        if (endChoice == "custom") LatLonField(endCustom, { endCustom = it; viewModel.persistTripEnd(it) }, label = "End (LAT, LON)", modifier = Modifier.fillMaxWidth())

        OutlinedTextField(
            value = durationSec, onValueChange = { durationSec = it.filter { c -> c.isDigit() }; viewModel.persistTripDuration(durationSec) },
            label = { Text("Duration (seconds)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )

        Button(
            onClick = { startPoint?.let { s -> endPoint?.let { e -> viewModel.startTrip(s, e, durationSec.toIntOrNull() ?: 60) } } },
            enabled = startPoint != null && endPoint != null,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Start trip") }
        if (startPoint == null || endPoint == null) {
            Text(
                tripError(startPoint != null, endPoint != null, startChoice, endChoice, current != null),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun tripError(startOk: Boolean, endOk: Boolean, startChoice: String, endChoice: String, hasCurrent: Boolean): String = when {
    !startOk && !endOk -> "Pick start and end points"
    !startOk -> if (startChoice == "current") "No current position"
        else if (startChoice == "custom") "Invalid start coords" else "Pick a start"
    else -> if (endChoice == "current") "No current position"
        else if (endChoice == "custom") "Invalid end coords" else "Pick an end"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PointPicker(selected: String, labels: List<String>, hasCurrent: Boolean, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = when (selected) {
                "current" -> if (hasCurrent) "Current position" else "Current (unmocked) position"
                "custom" -> "Custom Lat, LON"
                else -> selected
            },
            onValueChange = {},
            readOnly = true,
            label = { Text("Choose") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(if (hasCurrent) "Current position" else "Current (unmocked) position") },
                onClick = { onSelect("current"); expanded = false },
            )
            DropdownMenuItem(text = { Text("Custom Lat, LON") }, onClick = { onSelect("custom"); expanded = false })
            labels.forEach { l ->
                DropdownMenuItem(text = { Text(l) }, onClick = { onSelect(l); expanded = false })
            }
        }
    }
}
