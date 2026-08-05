package purpl.feign.ui.home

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import kotlin.math.abs
import purpl.feign.core.engine.MockMode
import purpl.feign.core.system.SystemSettingsLinks
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.model.GeoPoint
import purpl.feign.ui.AppViewModel

@Composable
fun HomeScreen(viewModel: AppViewModel) {
    val state by viewModel.engineState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val lat by viewModel.latInput.collectAsStateWithLifecycle()
    val lng by viewModel.lngInput.collectAsStateWithLifecycle()
    var pendingMessage by remember { mutableStateOf<String?>(null) }
    var showFavs by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Bookmark?>(null) }

    val fixedName = run {
        val p = state.fixed ?: state.current
        if (p == null) null
        else bookmarks.firstOrNull { abs(it.lat - p.lat) < 1e-6 && abs(it.lng - p.lng) < 1e-6 }?.label
    }

    LaunchedEffect(Unit) {
        viewModel.geoNotice.collectLatest { notice ->
            if (notice != null) { pendingMessage = notice; viewModel.clearGeoNotice() }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusCard(state.mode != MockMode.IDLE, state.current, state.error)

        pendingMessage?.let { Text(it, color = MaterialTheme.colorScheme.tertiary) }

        Text(if (fixedName != null) "Fixed position — $fixedName" else "Fixed position", style = MaterialTheme.typography.titleMedium)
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
            Button(
                onClick = {
                    if (state.mode == MockMode.IDLE) {
                        viewModel.requestNotifIfNeeded { viewModel.setFromInputsAndStart() }
                    } else {
                        viewModel.stop()
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(if (state.mode == MockMode.IDLE) "Start" else "Stop")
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

        HorizontalDivider()

        FavouritesSection(
            bookmarks = bookmarks,
            expanded = showFavs,
            canAddCurrent = state.current != null || state.fixed != null,
            onToggleExpanded = { showFavs = !showFavs },
            onAddCurrent = { viewModel.addCurrentToFavourites() },
            onStart = { b -> viewModel.requestNotifIfNeeded { viewModel.startFixedFromBookmark(b) } },
            onEdit = { b -> editing = b },
            onDelete = { viewModel.deleteBookmark(it) },
        )

        editing?.let { b ->
            EditBookmarkDialog(
                initial = b.label,
                onDismiss = { editing = null },
                onSave = { newLabel ->
                    if (newLabel.isNotBlank()) viewModel.renameBookmark(b, newLabel)
                    editing = null
                },
            )
        }
    }
}

@Composable
private fun StatusCard(active: Boolean, current: GeoPoint?, error: String?) {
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

@Composable
private fun FavouritesSection(
    bookmarks: List<Bookmark>,
    expanded: Boolean,
    canAddCurrent: Boolean,
    onToggleExpanded: () -> Unit,
    onAddCurrent: () -> Unit,
    onStart: (Bookmark) -> Unit,
    onEdit: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Favourites (${bookmarks.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = onAddCurrent, enabled = canAddCurrent) {
                    Text("+ Add current")
                }
            }
            if (bookmarks.isEmpty()) {
                Text("No favourites yet.", style = MaterialTheme.typography.bodySmall)
            } else {
                TextButton(onClick = onToggleExpanded, modifier = Modifier.fillMaxWidth()) {
                    Text(if (expanded) "Hide favourites" else "Show favourites")
                }
                if (expanded) {
                    bookmarks.forEach { b ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { onStart(b) }, modifier = Modifier.weight(1f)) {
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text(b.label)
                                    Text("${b.lat}, ${b.lng}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            IconButton(onClick = { onEdit(b) }) { Icon(Icons.Filled.Edit, contentDescription = "Edit name") }
                            IconButton(onClick = { onDelete(b) }) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditBookmarkDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var label by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit favourite") },
        text = { OutlinedTextField(label, { label = it }, label = { Text("Name") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onSave(label) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
