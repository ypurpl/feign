package purpl.feign.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocation
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.collectLatest
import purpl.feign.ui.components.LongPressTooltip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import org.burnoutcrew.reorderable.SpringDragCancelledAnimation
import org.burnoutcrew.reorderable.detectReorder
import org.burnoutcrew.reorderable.rememberReorderableLazyListState
import org.burnoutcrew.reorderable.reorderable
import purpl.feign.core.engine.MockMode
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.model.GeoPoint
import purpl.feign.ui.AppViewModel
import purpl.feign.ui.components.LatLonField
import purpl.feign.ui.components.parseLatLon

@Composable
fun HomeScreen(viewModel: AppViewModel) {
    val state by viewModel.engineState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val latLng by viewModel.latLngInput.collectAsStateWithLifecycle()
    var pendingMessage by remember { mutableStateOf<String?>(null) }
    var showFavs by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    var showAddFav by remember { mutableStateOf(false) }

    val fixedName = run {
        val p = state.fixed ?: state.current
        if (p == null) null
        else bookmarks.firstOrNull { abs(it.lat - p.lat) < 1e-6 && abs(it.lng - p.lng) < 1e-6 }?.label
    }

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.geoNotice.collectLatest { notice ->
            if (notice != null) { pendingMessage = notice; viewModel.clearGeoNotice() }
        }
        viewModel.toast.collectLatest { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusCard(state.mode != MockMode.IDLE, state.current, state.error)

        pendingMessage?.let { Text(it, color = MaterialTheme.colorScheme.tertiary) }

        Text(if (fixedName != null) "Fixed position — $fixedName" else "Fixed position", style = MaterialTheme.typography.titleMedium)
        LatLonField(value = latLng, onValue = viewModel::onLatLngChanged, modifier = Modifier.fillMaxWidth())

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
            IconButton(onClick = { viewModel.openInMaps(state.current) }, enabled = state.current != null) {
                LongPressTooltip("Open in maps") {
                Icon(Icons.Filled.Visibility, contentDescription = "Open in maps")
                }
            }
        }

        HorizontalDivider()

        JoystickRow(
            enabled = settings.joystickEnabled,
            canDraw = viewModel.canDrawOverlays(),
            onToggle = { viewModel.toggleJoystick(it) },
        )

        HorizontalDivider()

        FavouritesCard(
            bookmarks = bookmarks,
            expanded = showFavs,
            canAddCurrent = state.current != null || state.fixed != null,
            onToggleExpanded = { showFavs = !showFavs },
            onAddCurrent = { viewModel.addCurrentToFavourites() },
            onAddManual = { showAddFav = true },
            onStart = { b -> viewModel.requestNotifIfNeeded { viewModel.startFixedFromBookmark(b) } },
            onEditOne = { b -> editing = b },
            onDeleteOne = { b -> viewModel.deleteBookmark(b) },
            onDeleteMany = { ids -> viewModel.deleteBookmarks(ids) },
            onReorder = { ids -> viewModel.reorderBookmarks(ids) },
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
        if (showAddFav) {
            AddFavouriteDialog(
                onDismiss = { showAddFav = false },
                onSave = { label, point ->
                    if (bookmarks.any { abs(it.lat - point.lat) < 1e-6 && abs(it.lng - point.lng) < 1e-6 }) {
                        Toast.makeText(context, "Favourite already exists at this location", Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.addBookmark(label, point)
                    }
                    showAddFav = false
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
            Text("Joystick", style = MaterialTheme.typography.titleMedium)
            Text(
                if (!canDraw) "Grant overlay access" else "Overlay while mocking",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(checked = enabled, onCheckedChange = onToggle)
    }
}

@Composable
private fun FavouritesCard(
    bookmarks: List<Bookmark>,
    expanded: Boolean,
    canAddCurrent: Boolean,
    onToggleExpanded: () -> Unit,
    onAddCurrent: () -> Unit,
    onAddManual: () -> Unit,
    onStart: (Bookmark) -> Unit,
    onEditOne: (Bookmark) -> Unit,
    onDeleteOne: (Bookmark) -> Unit,
    onDeleteMany: (List<Long>) -> Unit,
    onReorder: (List<Long>) -> Unit,
) {
    var editMode by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Long>() }
    var confirmIds by remember { mutableStateOf<List<Long>?>(null) }

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Favourites", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                FilledTonalIconButton(onClick = { editMode = !editMode; selected.clear() }) {
                    LongPressTooltip("Edit favourites") {
                    Icon(Icons.Filled.Edit, contentDescription = if (editMode) "Done" else "Edit")
                    }
                }
                LongPressTooltip("Add favourite") {
                FilledTonalIconButton(onClick = onAddManual) { Icon(Icons.Filled.Add, contentDescription = "Add") }
                }
                FilledTonalIconButton(onClick = onAddCurrent, enabled = canAddCurrent) {
                    LongPressTooltip("Add current position") {
                    Icon(Icons.Filled.AddLocation, contentDescription = "Add current")
                    }
                }
            }

            if (bookmarks.isEmpty()) {
                Text("No favourites.", style = MaterialTheme.typography.bodySmall)
            } else if (editMode) {
                FavouritesEditor(
                    bookmarks = bookmarks,
                    selected = selected,
                    expanded = expanded,
                    onToggleExpanded = onToggleExpanded,
                    onStart = onStart,
                    onEditOne = onEditOne,
                    onDeleteOneRequest = { b -> confirmIds = listOf(b.id) },
                    onReorder = onReorder,
                )
                if (selected.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { confirmIds = selected.toList() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (selected.size == 1) "Delete 1 favourite" else "Delete ${selected.size} favourites") }
                }
            } else {
                val visible = if (expanded) bookmarks else bookmarks.take(3)
                visible.forEach { b ->
                    TextButton(onClick = { onStart(b) }, modifier = Modifier.fillMaxWidth()) {
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(b.label)
                            Text("${b.lat}, ${b.lng}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (bookmarks.size > 3) {
                    TextButton(onClick = onToggleExpanded, modifier = Modifier.fillMaxWidth()) {
                        Text(if (expanded) "Show less" else "View all (${bookmarks.size})")
                    }
                }
            }
        }
    }

    confirmIds?.let { ids ->
        AlertDialog(
            onDismissRequest = { confirmIds = null },
            title = { Text(if (ids.size == 1) "Delete favourite?" else "Delete ${ids.size} favourites?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteMany(ids); selected.removeAll(ids.toSet()); confirmIds = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmIds = null }) { Text("Cancel") } },
        )
    }
}

/** Edit-mode favourites: checkboxes, drag handles, per-row edit/delete. */
@Composable
private fun FavouritesEditor(
    bookmarks: List<Bookmark>,
    selected: SnapshotStateList<Long>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onStart: (Bookmark) -> Unit,
    onEditOne: (Bookmark) -> Unit,
    onDeleteOneRequest: (Bookmark) -> Unit,
    onReorder: (List<Long>) -> Unit,
) {
    val local = remember { mutableStateListOf<Bookmark>() }
    LaunchedEffect(bookmarks) { local.clear(); local.addAll(bookmarks) }

    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(
        { from, to ->
            val moved = local.removeAt(from.index)
            local.add(to.index, moved)
            onReorder(local.map { it.id })
        },
        listState,
        { _, _ -> true },
        { _, _ -> },
        0.dp,
        SpringDragCancelledAnimation(),
    )

    LazyColumn(state = listState, modifier = Modifier.heightIn(max = 300.dp)) {
        itemsIndexed(local, key = { _, b -> b.id }) { _, b ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .reorderable(reorderState),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = b.id in selected,
                    onCheckedChange = { checked -> if (checked) selected.add(b.id) else selected.remove(b.id) },
                )
                Row(Modifier.weight(1f)) {
                    Text(b.label, Modifier.weight(1f))
                    IconButton(onClick = { onEditOne(b) }) { Icon(Icons.Filled.Edit, contentDescription = "Rename") }
                    IconButton(onClick = { onDeleteOneRequest(b) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete")
                    }
                }
                Icon(
                    Icons.Filled.Menu,
                    contentDescription = "Drag to reorder",
                    modifier = Modifier.detectReorder(reorderState),
                )
            }
        }
    }
}

@Composable
private fun AddFavouriteDialog(onDismiss: () -> Unit, onSave: (String, GeoPoint) -> Unit) {
    var label by remember { mutableStateOf("") }
    var latLon by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add favourite") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(label, { label = it }, label = { Text("Label") }, singleLine = true)
                LatLonField(latLon, { latLon = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                parseLatLon(latLon)?.let { onSave(label.ifBlank { "Favourite" }, it) } ?: onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EditBookmarkDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var label by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename") },
        text = { OutlinedTextField(label, { label = it }, label = { Text("Name") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onSave(label) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
