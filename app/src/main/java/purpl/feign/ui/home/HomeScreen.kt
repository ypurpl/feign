package purpl.feign.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.collectLatest
import purpl.feign.core.engine.MockMode
import purpl.feign.core.system.SystemSettingsLinks
import purpl.feign.ui.AppViewModel

@Composable
fun HomeScreen(viewModel: AppViewModel) {
    val state by viewModel.engineState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val lat by viewModel.latInput.collectAsStateWithLifecycle()
    val lng by viewModel.lngInput.collectAsStateWithLifecycle()
    var pendingMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.geoNotice.collectLatest { notice ->
            if (notice != null) {
                pendingMessage = notice
                viewModel.clearGeoNotice()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusCard(state.mode != MockMode.IDLE, state.current, state.error)

        pendingMessage?.let { Text(it, color = MaterialTheme.colorScheme.tertiary) }

        Text("Fixed position", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = lat, onValueChange = { viewModel.onLatLngChanged(it, lng) },
                label = { Text("Latitude") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = lng, onValueChange = { viewModel.onLatLngChanged(lat, it) },
                label = { Text("Longitude") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { viewModel.setFromInputsAndStart() }, modifier = Modifier.weight(1f)) {
                Text(if (state.mode == MockMode.IDLE) "Set & start" else "Apply position")
            }
            OutlinedButton(onClick = { viewModel.openInMaps(state.current) }, enabled = state.current != null) {
                Text("Open in maps")
            }
        }

        HorizontalDivider()

        JoystickRow(
            enabled = settings.joystickEnabled,
            canDraw = viewModel.canDrawOverlays(),
            onToggle = { viewModel.toggleJoystick(it) },
        )
    }
}

@Composable
private fun StatusCard(active: Boolean, current: purpl.feign.data.model.GeoPoint?, error: String?) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
        containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    )) {
        Column(Modifier.padding(16.dp)) {
            Text(if (active) "● Mocking active" else "○ Mocking off", style = MaterialTheme.typography.titleMedium)
            current?.let {
                Text("$it", style = MaterialTheme.typography.bodyLarge)
            } ?: Text("No position set yet", style = MaterialTheme.typography.bodyMedium)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun JoystickRow(enabled: Boolean, canDraw: Boolean, onToggle: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Joystick overlay", style = MaterialTheme.typography.titleMedium)
            Text(
                if (!canDraw) "Requires 'Display over other apps' permission" else "Controlled over other apps while mocking",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(checked = enabled, onCheckedChange = onToggle)
    }
}
