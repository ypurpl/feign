@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package purpl.feign.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.burnoutcrew.reorderable.ReorderableItem
import org.burnoutcrew.reorderable.SpringDragCancelledAnimation
import org.burnoutcrew.reorderable.detectReorder
import org.burnoutcrew.reorderable.rememberReorderableLazyListState
import org.burnoutcrew.reorderable.reorderable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import purpl.feign.core.engine.MockMode
import purpl.feign.core.engine.MockUiState
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.model.GeoPoint
import purpl.feign.ui.AppViewModel
import purpl.feign.ui.FavouritesSortMode
import purpl.feign.ui.components.LongPressTooltip
import purpl.feign.ui.components.LatLonField
import purpl.feign.ui.components.SectionHeader
import purpl.feign.ui.components.formatLatLon
import purpl.feign.ui.components.feignSnackbar
import purpl.feign.ui.components.parseLatLon
import purpl.feign.ui.components.rememberTapHaptic
import purpl.feign.ui.icons.FeignIcons
import purpl.feign.ui.icons.vector
import kotlin.math.abs

/**
 * Home: the mocking console.
 *
 * 1. **Hero** — live engine status (state, coordinates, provider chips, error).
 * 2. **Position** — LAT/LON entry + the big start/stop control.
 * 3. **Checklist** — first-launch setup checklist (dismissible).
 * 4. **Favourites** — search, sort, edit/reorder, swipe-to-delete with undo.
 * 5. **Joystick** — overlay toggle + nudge pad while a fixed position mocks.
 */
@Composable
fun HomeScreen(viewModel: AppViewModel, reselectEvents: Flow<NavKey>) {
    val state by viewModel.engineState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val latLng by viewModel.latLngInput.collectAsStateWithLifecycle()
    val snackbar = feignSnackbar()
    val scope = rememberCoroutineScope()
    val haptic = rememberTapHaptic(settings.hapticsEnabled)
    val context = LocalContext.current

    val scrollState = rememberScrollState()
    LaunchedEffect(reselectEvents) {
        reselectEvents.collect { scrollState.scrollTo(0) }
    }

    var editing by remember { mutableStateOf<Bookmark?>(null) }
    var showAddFav by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    // Label of the bookmark matching the current fixed position, for the hero subtitle.
    val fixedName = run {
        val p = state.fixed ?: state.current
        if (p == null) null
        else bookmarks.firstOrNull { abs(it.lat - p.lat) < 1e-6 && abs(it.lng - p.lng) < 1e-6 }?.label
    }

    val filtered = if (query.isBlank()) bookmarks else bookmarks.filter {
        it.label.contains(query, ignoreCase = true) ||
            formatLatLon(GeoPoint(it.lat, it.lng)).contains(query)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        HeroCard(state = state, fixedName = fixedName)

        PositionCard(
            state = state,
            latLng = latLng,
            onLatLng = viewModel::onLatLngChanged,
            onStartStop = {
                if (state.mode == MockMode.IDLE) {
                    haptic()
                    viewModel.requestNotifIfNeeded { viewModel.setFromInputsAndStart() }
                } else {
                    haptic()
                    viewModel.stop()
                }
            },
            onOpenInMaps = { viewModel.openInMaps(state.current) },
            onCopy = {
                val p = state.current ?: return@PositionCard
                val clip = ClipData.newPlainText("Feign position", formatLatLon(p))
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
                scope.launch { snackbar.showSnackbar("Coordinates copied") }
            },
        )

        if (!settings.checklistDismissed) {
            ChecklistCard(
                state = state,
                hasBookmarks = bookmarks.isNotEmpty(),
                joystickEnabled = settings.joystickEnabled,
                notificationsOk = viewModel.canPostNotifications(),
                onDismiss = viewModel::dismissChecklist,
                onGrantNotifications = { viewModel.requestNotifIfNeeded {} },
                onEnableJoystick = { viewModel.toggleJoystick(true) },
            )
        }

        FavouritesSection(
            bookmarks = filtered,
            totalCount = bookmarks.size,
            query = query,
            onQuery = { query = it },
            sortMode = sortMode,
            showSortMenu = showSortMenu,
            onSortMenu = { showSortMenu = it },
            onSort = { mode ->
                viewModel.setSortMode(mode)
                showSortMenu = false
            },
            canAddCurrent = state.current != null || state.fixed != null,
            onAddCurrent = viewModel::addCurrentToFavourites,
            onAddManual = { showAddFav = true },
            onStart = { b ->
                haptic()
                viewModel.requestNotifIfNeeded { viewModel.startFixedFromBookmark(b) }
            },
            onCopy = { b ->
                val clip = ClipData.newPlainText(
                    "Feign position",
                    formatLatLon(GeoPoint(b.lat, b.lng)),
                )
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
                scope.launch { snackbar.showSnackbar("Coordinates copied") }
            },
            onOpenInMaps = { b -> viewModel.openInMaps(GeoPoint(b.lat, b.lng)) },
            onEditOne = { editing = it },
            onDelete = { b ->
                viewModel.deleteBookmark(b)
                scope.launch {
                    val result = snackbar.showSnackbar(
                        message = "Deleted “${b.label}”",
                        actionLabel = "Undo",
                        withDismissAction = true,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoDeleteBookmark(b)
                }
            },
            onDeleteMany = { ids -> viewModel.deleteBookmarks(ids) },
            onReorder = viewModel::reorderBookmarks,
        )

        JoystickCard(
            state = state,
            enabled = settings.joystickEnabled,
            canDraw = viewModel.canDrawOverlays(),
            step = settings.joystickStepDegrees,
            onToggle = { viewModel.toggleJoystick(it) },
            onNudge = { dLat, dLng -> viewModel.engine.nudge(dLat, dLng) },
            onReset = { state.fixed?.let { viewModel.engine.setFixed(it) } },
        )

        Spacer(Modifier.height(8.dp))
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
}

// ---- Hero ----

@Composable
private fun HeroCard(state: MockUiState, fixedName: String?) {
    val active = state.mode != MockMode.IDLE
    val container by animateColorAsState(
        if (active) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "heroContainer",
    )

    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier
                        .size(52.dp)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (active) FeignIcons.GpsFixed.vector() else FeignIcons.GpsOff.vector(),
                        contentDescription = null,
                        tint = if (active) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        when (state.mode) {
                            MockMode.IDLE -> "Idle"
                            MockMode.FIXED -> if (fixedName != null) "Mocking — $fixedName" else "Mocking fixed"
                            MockMode.TRIP -> "Trip in progress"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.current != null) {
                        Text(
                            formatLatLon(state.current),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProviderChip("GPS", active = "gps" in state.providersActive)
                ProviderChip("Network", active = "network" in state.providersActive)
                ProviderChip("Fused", active = state.fusedActive)
            }

            state.error?.let {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        FeignIcons.Warning.vector(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun ProviderChip(label: String, active: Boolean) {
    AssistChip(
        onClick = {},
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        leadingIcon = {
            Icon(
                if (active) FeignIcons.Check.vector() else FeignIcons.Circle.vector(),
                contentDescription = null,
                modifier = Modifier.size(AssistChipDefaults.IconSize),
            )
        },
    )
}

// ---- Position + start/stop ----

@Composable
private fun PositionCard(
    state: MockUiState,
    latLng: String,
    onLatLng: (String) -> Unit,
    onStartStop: () -> Unit,
    onOpenInMaps: () -> Unit,
    onCopy: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LatLonField(
                value = latLng,
                onValue = onLatLng,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onStartStop,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    Icon(
                        if (state.mode == MockMode.IDLE) FeignIcons.PlayArrow.vector() else FeignIcons.Stop.vector(),
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (state.mode == MockMode.IDLE) "Start mocking" else "Stop mocking",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                LongPressTooltip("Open in maps") {
                    FilledTonalIconButton(onClick = onOpenInMaps, enabled = state.current != null) {
                        Icon(FeignIcons.Visibility.vector(), contentDescription = "Open in maps")
                    }
                }
                LongPressTooltip("Copy coordinates") {
                    FilledTonalIconButton(onClick = onCopy, enabled = state.current != null) {
                        Icon(FeignIcons.ContentCopy.vector(), contentDescription = "Copy coordinates")
                    }
                }
            }
        }
    }
}

// ---- Checklist ----

@Composable
private fun ChecklistCard(
    state: MockUiState,
    hasBookmarks: Boolean,
    joystickEnabled: Boolean,
    notificationsOk: Boolean,
    onDismiss: () -> Unit,
    onGrantNotifications: () -> Unit,
    onEnableJoystick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Get started",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(FeignIcons.Close.vector(), contentDescription = "Dismiss checklist")
                }
            }
            ChecklistRow(done = state.fixed != null, label = "Pick a location below or from favourites")
            ChecklistRow(
                done = notificationsOk,
                label = "Allow notifications (mocking service)",
                action = if (notificationsOk) null else { { TextButton(onClick = onGrantNotifications) { Text("Grant") } } },
            )
            ChecklistRow(
                done = joystickEnabled,
                label = "Joystick overlay (optional)",
                action = if (joystickEnabled) null else { { TextButton(onClick = onEnableJoystick) { Text("Enable") } } },
            )
            ChecklistRow(done = hasBookmarks, label = "Save a favourite location")
            ChecklistRow(done = state.trip != null, label = "Run a trip (optional)")
        }
    }
}

@Composable
private fun ChecklistRow(
    done: Boolean,
    label: String,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            if (done) FeignIcons.CheckCircle.vector() else FeignIcons.Circle.vector(),
            contentDescription = null,
            tint = if (done) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

// ---- Favourites ----

@Composable
private fun FavouritesSection(
    bookmarks: List<Bookmark>,
    totalCount: Int,
    query: String,
    onQuery: (String) -> Unit,
    sortMode: FavouritesSortMode,
    showSortMenu: Boolean,
    onSortMenu: (Boolean) -> Unit,
    onSort: (FavouritesSortMode) -> Unit,
    canAddCurrent: Boolean,
    onAddCurrent: () -> Unit,
    onAddManual: () -> Unit,
    onStart: (Bookmark) -> Unit,
    onCopy: (Bookmark) -> Unit,
    onOpenInMaps: (Bookmark) -> Unit,
    onEditOne: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
    onDeleteMany: (List<Long>) -> Unit,
    onReorder: (List<Long>) -> Unit,
) {
    var editMode by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Long>() }
    var confirmIds by remember { mutableStateOf<List<Long>?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(
            title = if (query.isBlank()) "Favourites" else "Favourites (${bookmarks.size})",
            icon = FeignIcons.Place,
            action = {
                Box {
                    LongPressTooltip("Sort favourites") {
                        FilledTonalIconButton(onClick = { onSortMenu(true) }) {
                            Icon(FeignIcons.Sort.vector(), contentDescription = "Sort favourites")
                        }
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { onSortMenu(false) }) {
                        FavouritesSortMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label) },
                                leadingIcon = {
                                    Icon(
                                        if (mode == sortMode) FeignIcons.Check.vector() else FeignIcons.Circle.vector(),
                                        contentDescription = null,
                                    )
                                },
                                onClick = { onSort(mode) },
                            )
                        }
                    }
                }
                LongPressTooltip(if (editMode) "Done editing" else "Edit favourites") {
                    FilledTonalIconButton(onClick = { editMode = !editMode; selected.clear() }) {
                        Icon(FeignIcons.Edit.vector(), contentDescription = if (editMode) "Done" else "Edit")
                    }
                }
                LongPressTooltip("Add favourite") {
                    FilledTonalIconButton(onClick = onAddManual) {
                        Icon(FeignIcons.Add.vector(), contentDescription = "Add favourite")
                    }
                }
                LongPressTooltip("Add current position") {
                    FilledTonalIconButton(onClick = onAddCurrent, enabled = canAddCurrent) {
                        Icon(FeignIcons.AddLocation.vector(), contentDescription = "Add current position")
                    }
                }
            },
        )

        if (totalCount > 4) {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                placeholder = { Text("Search favourites") },
                leadingIcon = { Icon(FeignIcons.Search.vector(), contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
            )
        }

        if (bookmarks.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        FeignIcons.Place.vector(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        if (query.isBlank()) "No favourites yet — add one above."
                        else "No favourites match “$query”.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else if (editMode) {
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
        } else {
            bookmarks.forEach { b ->
                SwipeToDeleteFavourite(
                    bookmark = b,
                    onDelete = { onDelete(b) },
                    onStart = { onStart(b) },
                    onCopy = { onCopy(b) },
                    onOpenInMaps = { onOpenInMaps(b) },
                    onEdit = { onEditOne(b) },
                )
            }
        }
    }

    confirmIds?.let { ids ->
        AlertDialog(
            onDismissRequest = { confirmIds = null },
            title = { Text(if (ids.size == 1) "Delete favourite?" else "Delete ${ids.size} favourites?") },
            text = { Text("You can undo a single delete from the snackbar.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteMany(ids)
                    selected.removeAll(ids.toSet())
                    confirmIds = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmIds = null }) { Text("Cancel") } },
        )
    }
}

/** One favourite row: tap starts mocking; swipe deletes (with undo); overflow menu. */
@Composable
private fun SwipeToDeleteFavourite(
    bookmark: Bookmark,
    onDelete: () -> Unit,
    onStart: () -> Unit,
    onCopy: () -> Unit,
    onOpenInMaps: () -> Unit,
    onEdit: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            if (target == SwipeToDismissBoxValue.StartToEnd) {
                onDelete()
                true
            } else {
                false
            }
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.large),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    FeignIcons.Delete.vector(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(end = 24.dp),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onStart).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        FeignIcons.Place.vector(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(bookmark.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        formatLatLon(GeoPoint(bookmark.lat, bookmark.lng)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(FeignIcons.MoreVert.vector(), contentDescription = "More options")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Start mocking") },
                            leadingIcon = { Icon(FeignIcons.PlayArrow.vector(), contentDescription = null) },
                            onClick = { menuOpen = false; onStart() },
                        )
                        DropdownMenuItem(
                            text = { Text("Copy coordinates") },
                            leadingIcon = { Icon(FeignIcons.ContentCopy.vector(), contentDescription = null) },
                            onClick = { menuOpen = false; onCopy() },
                        )
                        DropdownMenuItem(
                            text = { Text("Open in maps") },
                            leadingIcon = { Icon(FeignIcons.Visibility.vector(), contentDescription = null) },
                            onClick = { menuOpen = false; onOpenInMaps() },
                        )
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(FeignIcons.Edit.vector(), contentDescription = null) },
                            onClick = { menuOpen = false; onEdit() },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            leadingIcon = { Icon(FeignIcons.Delete.vector(), contentDescription = null) },
                            onClick = { menuOpen = false; onDelete() },
                        )
                    }
                }
            }
        }
    }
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

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .reorderable(reorderState)
                .padding(vertical = 4.dp),
        ) {
            items(local.size) { index ->
                val b = local[index]
                ReorderableItem(reorderState, key = b.id) { dragging ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh
                                    else MaterialTheme.colorScheme.surfaceContainer,
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Checkbox(
                            checked = b.id in selected,
                            onCheckedChange = { checked ->
                                if (checked) selected.add(b.id) else selected.remove(b.id)
                            },
                        )
                        Icon(
                            FeignIcons.DragHandle.vector(),
                            contentDescription = "Drag to reorder",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.detectReorder(reorderState),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(b.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                formatLatLon(GeoPoint(b.lat, b.lng)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onEditOne(b) }) {
                            Icon(FeignIcons.Edit.vector(), contentDescription = "Rename ${b.label}")
                        }
                        IconButton(onClick = { onDeleteOneRequest(b) }) {
                            Icon(FeignIcons.Delete.vector(), contentDescription = "Delete ${b.label}")
                        }
                    }
                }
            }
        }
    }
}

// ---- Joystick ----

@Composable
private fun JoystickCard(
    state: MockUiState,
    enabled: Boolean,
    canDraw: Boolean,
    step: Double,
    onToggle: (Boolean) -> Unit,
    onNudge: (Double, Double) -> Unit,
    onReset: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column {
            ListItem(
                leadingContent = { Icon(FeignIcons.Gamepad.vector(), contentDescription = null) },
                headlineContent = { Text("Joystick") },
                supportingContent = {
                    Text(
                        if (!canDraw) "Grant overlay access" else "Overlay while mocking",
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                trailingContent = { Switch(checked = enabled, onCheckedChange = onToggle) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle(!enabled) },
            )
            if (state.mode == MockMode.FIXED) {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NudgeButton(FeignIcons.ArrowBack, rotation = 90f) { onNudge(step, 0.0) }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NudgeButton(FeignIcons.ArrowBack, rotation = 0f) { onNudge(0.0, -step) }
                        FilledTonalIconButton(onClick = onReset) {
                            Icon(FeignIcons.MyLocation.vector(), contentDescription = "Reset offset")
                        }
                        NudgeButton(FeignIcons.ArrowBack, rotation = 180f) { onNudge(0.0, step) }
                    }
                    NudgeButton(FeignIcons.ArrowBack, rotation = 270f) { onNudge(-step, 0.0) }
                    Text(
                        "Nudge ≈ ${(step * 111_320).toInt()} m",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun NudgeButton(icon: FeignIcons, rotation: Float, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick) {
        Icon(
            icon.vector(),
            contentDescription = null,
            modifier = Modifier.rotate(rotation),
        )
    }
}

// ---- Dialogs ----

@Composable
private fun AddFavouriteDialog(onDismiss: () -> Unit, onSave: (String, GeoPoint) -> Unit) {
    var label by remember { mutableStateOf("") }
    var coords by remember { mutableStateOf("") }
    val valid = parseLatLon(coords) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add favourite") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LatLonField(value = coords, onValue = { coords = it }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val p = parseLatLon(coords) ?: return@TextButton
                    onSave(label.ifBlank { formatLatLon(p) }, p)
                },
                enabled = valid,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EditBookmarkDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var label by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename favourite") },
        text = {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(label) }, enabled = label.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}