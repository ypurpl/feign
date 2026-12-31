package purpl.feign.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddLocation
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.burnoutcrew.reorderable.SpringDragCancelledAnimation
import org.burnoutcrew.reorderable.detectReorder
import org.burnoutcrew.reorderable.rememberReorderableLazyListState
import org.burnoutcrew.reorderable.reorderable
import purpl.feign.core.engine.MockMode
import purpl.feign.core.engine.MockUiState
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.model.GeoPoint
import purpl.feign.ui.AppViewModel
import purpl.feign.ui.FavouritesSortMode
import purpl.feign.ui.components.LatLonField
import purpl.feign.ui.components.LocalFeignSnackbar
import purpl.feign.ui.components.LongPressTooltip
import purpl.feign.ui.components.OptionPickerField
import purpl.feign.ui.components.RadioOptionDialog
import purpl.feign.ui.components.formatLatLon
import purpl.feign.ui.components.parseLatLon
import kotlin.math.abs

@Composable
fun HomeScreen(viewModel: AppViewModel) {
    val state by viewModel.engineState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val latLng by viewModel.latLngInput.collectAsStateWithLifecycle()
    val snackbar = LocalFeignSnackbar.current

    var editing by remember { mutableStateOf<Bookmark?>(null) }
    var showAddFav by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }

    // Label of the bookmark matching the current fixed position, for the section title.
    val fixedName = run {
        val p = state.fixed ?: state.current
        if (p == null) null
        else bookmarks.firstOrNull { abs(it.lat - p.lat) < 1e-6 && abs(it.lng - p.lng) < 1e-6 }?.label
    }

    LaunchedEffect(Unit) {
        launch {
            viewModel.geoNotice.collectLatest { notice ->
                if (notice != null) {
                    snackbar.showSnackbar(notice)
                    viewModel.clearGeoNotice()
                }
            }
        }
        launch {
            viewModel.toast.collectLatest { snackbar.showSnackbar(it) }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusCard(state)

        Text(
            if (fixedName != null) "Fixed position — $fixedName" else "Fixed position",
            style = MaterialTheme.typography.titleMedium,
        )
        LatLonField(value = latLng, onValue = viewModel::onLatLngChanged, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
            LongPressTooltip("Open in maps") {
                IconButton(onClick = { viewModel.openInMaps(state.current) }, enabled = state.current != null) {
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
            canAddCurrent = state.current != null || state.fixed != null,
            onAddCurrent = { viewModel.addCurrentToFavourites() },
            onAddManual = { showAddFav = true },
            onSort = { showSortDialog = true },
            onStart = { b -> viewModel.requestNotifIfNeeded { viewModel.startFixedFromBookmark(b) } },
            onEditOne = { b -> editing = b },
            onDeleteMany = { ids -> viewModel.deleteBookmarks(ids) },
            onReorder = { ids -> viewModel.reorderBookmarks(ids) },
        )
    }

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
                viewModel.addBookmark(label, point)
                showAddFav = false
            },
        )
    }
    if (showSortDialog) {
        RadioOptionDialog(
            title = "Sort favourites by",
            options = FavouritesSortMode.entries.map { it.label to it },
            selected = { it == sortMode },
            onSelect = { viewModel.setSortMode(it); showSortDialog = false },
            onDismiss = { showSortDialog = false },
        )
    }
}

/** Live mocking status: state, current coordinates (copyable), and any engine error. */
@Composable
private fun StatusCard(state: MockUiState) {
    val active = state.mode != MockMode.IDLE
    val current = state.current
    val snackbar = LocalFeignSnackbar.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (active) Icons.Rounded.GpsFixed else Icons.Rounded.GpsOff,
                        contentDescription = null,
                        tint = if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(if (active) "Mocking active" else "Mocking off", style = MaterialTheme.typography.titleMedium)
                }
                if (current != null) {
                    Text(formatLatLon(current), style = MaterialTheme.typography.headlineSmall)
                } else {
                    Text("No position set yet", style = MaterialTheme.typography.bodyMedium)
                }
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (current != null) {
                LongPressTooltip("Copy coordinates") {
                    IconButton(onClick = {
                        val clip = ClipData.newPlainText("Feign position", formatLatLon(current))
                        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
                        scope.launch { snackbar.showSnackbar("Coordinates copied") }
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy coordinates")
                    }
                }
            }
        }
    }
}

@Composable
private fun JoystickRow(enabled: Boolean, canDraw: Boolean, onToggle: (Boolean) -> Unit) {
    ListItem(
        leadingContent = { Icon(Icons.Rounded.Gamepad, contentDescription = null) },
        headlineContent = { Text("Joystick") },
        supportingContent = {
            Text(
                if (!canDraw) "Grant overlay access" else "Overlay while mocking",
                style = MaterialTheme.typography.bodySmall,
            )
        },
        trailingContent = { Switch(checked = enabled, onCheckedChange = onToggle) },
        modifier = Modifier.fillMaxWidth().clickable { onToggle(!enabled) },
    )
}

@Composable
private fun FavouritesCard(
    bookmarks: List<Bookmark>,
    canAddCurrent: Boolean,
    onAddCurrent: () -> Unit,
    onAddManual: () -> Unit,
    onSort: () -> Unit,
    onStart: (Bookmark) -> Unit,
    onEditOne: (Bookmark) -> Unit,
    onDeleteMany: (List<Long>) -> Unit,
    onReorder: (List<Long>) -> Unit,
) {
    var editMode by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Long>() }
    var confirmIds by remember { mutableStateOf<List<Long>?>(null) }

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Favourites", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                LongPressTooltip("Sort favourites") {
                    FilledTonalIconButton(onClick = onSort) {
                        Icon(Icons.Rounded.Sort, contentDescription = "Sort favourites")
                    }
                }
                LongPressTooltip(if (editMode) "Done editing" else "Edit favourites") {
                    FilledTonalIconButton(onClick = { editMode = !editMode; selected.clear() }) {
                        Icon(Icons.Rounded.Edit, contentDescription = if (editMode) "Done" else "Edit")
                    }
                }
                LongPressTooltip("Add favourite") {
                    FilledTonalIconButton(onClick = onAddManual) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add favourite")
                    }
                }
                LongPressTooltip("Add current position") {
                    FilledTonalIconButton(onClick = onAddCurrent, enabled = canAddCurrent) {
                        Icon(Icons.Rounded.AddLocation, contentDescription = "Add current position")
                    }
                }
            }

            when {
                bookmarks.isEmpty() -> Text(
                    "No favourites yet.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                editMode -> {
                    FavouritesEditor(
                        bookmarks = bookmarks,
                        selected = selected,
                        onEditOne = onEditOne,
                        onDeleteOneRequest = { b -> confirmIds = listOf(b.id) },
                        onReorder = onReorder,
                    )
                    if (selected.isNotEmpty()) {
                        Button(
                            onClick = { confirmIds = selected.toList() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (selected.size == 1) "Delete 1 favourite" else "Delete ${selected.size} favourites")
                        }
                    }
                }
                else -> bookmarks.forEach { b -> FavouriteRow(b.label, formatLatLon(GeoPoint(b.lat, b.lng))) { onStart(b) } }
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

/** A favourite row in view mode: tap starts mocking at it. */
@Composable
private fun FavouriteRow(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        leadingContent = {
            Icon(Icons.Rounded.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodySmall) },
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}

/** Edit-mode favourites: checkboxes, drag handles, per-row edit/delete. */
@Composable
private fun FavouritesEditor(
    bookmarks: List<Bookmark>,
    selected: SnapshotStateList<Long>,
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
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(b.label, Modifier.weight(1f))
                    IconButton(onClick = { onEditOne(b) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Rename ${b.label}")
                    }
                    IconButton(onClick = { onDeleteOneRequest(b) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete ${b.label}")
                    }
                }
                Icon(
                    Icons.Rounded.DragHandle,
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