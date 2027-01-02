package purpl.feign.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.bookmarks.BookmarksRepository
import purpl.feign.data.model.GeoPoint
import purpl.feign.ui.components.parseLatLon
import purpl.feign.data.settings.AppSettings
import purpl.feign.data.settings.PaletteMode
import purpl.feign.data.settings.SettingsRepository
import purpl.feign.data.settings.ThemeMode
import purpl.feign.geouri.GeoUri
import purpl.feign.core.engine.MockEngine
import purpl.feign.core.engine.MockUiState
import purpl.feign.core.system.SystemSettingsLinks
import purpl.feign.data.backup.BackupManager
import purpl.feign.data.backup.BackupScheduler
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val engine: MockEngine,
    private val settingsRepository: SettingsRepository,
    private val bookmarksRepository: BookmarksRepository,
    private val backupScheduler: BackupScheduler,
    private val backupManager: BackupManager,
) : ViewModel() {

    val engineState: StateFlow<MockUiState> = engine.state

    val settings: StateFlow<AppSettings> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    // Theme reacts only to themeMode changes — not to every other settings write.
    val themeMode: StateFlow<ThemeMode> =
        settingsRepository.settings.map { it.themeMode }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)

    // Palette reacts only to palette changes (same reasoning as themeMode).
    val palette: StateFlow<PaletteMode> =
        settingsRepository.settings.map { it.palette }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PaletteMode.DYNAMIC)

    // Favourites sort order — persisted, and the single driver of the bookmarks stream.
    private val sortModes: Flow<FavouritesSortMode> = settingsRepository.settings.map { s ->
        runCatching { FavouritesSortMode.valueOf(s.favouritesSortMode) }
            .getOrDefault(FavouritesSortMode.CUSTOM)
    }
    val sortMode: StateFlow<FavouritesSortMode> = sortModes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FavouritesSortMode.CUSTOM)

    /** The favourites list according to the current sort mode. */
    val bookmarks: StateFlow<List<Bookmark>> = sortModes.flatMapLatest { mode ->
        when (mode) {
            FavouritesSortMode.NAME -> bookmarksRepository.observeByName()
            FavouritesSortMode.LAST_USED -> bookmarksRepository.observeByLastUsed()
            FavouritesSortMode.DATE_ADDED -> bookmarksRepository.observeByDateAdded()
            FavouritesSortMode.CUSTOM -> bookmarksRepository.observeByCustomOrder()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Switches favourites sort mode (persisted). */
    fun setSortMode(mode: FavouritesSortMode) {
        viewModelScope.launch { settingsRepository.setFavouritesSortMode(mode.name) }
    }

    // Home coordinate input ("LAT, LON") + geo-intent prefill.
    val latLngInput = MutableStateFlow("")
    val geoNotice = MutableStateFlow<String?>(null)
    val backupMessage = MutableStateFlow<String?>(null)

    // One-shot request events (no replay) so returning from a permission screen never
    // re-fires them: a StateFlow would re-emit its current value on every onResume.
    private val _overlayRequest = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val overlayRequest: SharedFlow<Unit> = _overlayRequest.asSharedFlow()
    private val _notifRequest = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val notifRequest: SharedFlow<Unit> = _notifRequest.asSharedFlow()
    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private var pendingAction: (() -> Unit)? = null

    init {
        viewModelScope.launch {
            val s = settingsRepository.settings.first()
            val lat = s.lastLat; val lng = s.lastLng
            if (lat != null && lng != null) {
                latLngInput.value = "$lat, $lng"
            }
            backupScheduler.ensureScheduled(settingsRepository.settings)
        }
    }

    // ---- Location ----
    fun onGeoIntent(data: String?) {
        val uri = GeoUri.parse(data ?: return)
        if (uri != null) {
            geoNotice.value = "Linked geo: ${uri.lat},${uri.lng}"
            applyInputs(uri.lat, uri.lng)
        } else if (data?.startsWith("geo:", ignoreCase = true) == true) {
            geoNotice.value = "Address search is unavailable offline."
        }
    }

    fun clearGeoNotice() { geoNotice.value = null }

    fun canDrawOverlays(): Boolean = SystemSettingsLinks.canDrawOverlays(context)

    fun applyInputs(lat: Double, lng: Double) {
        latLngInput.value = "$lat, $lng"
        viewModelScope.launch { settingsRepository.setLastPosition(lat, lng) }
    }

    fun onLatLngChanged(latLng: String) {
        latLngInput.value = latLng
        parseLatLon(latLng)?.let { p ->
            viewModelScope.launch { settingsRepository.setLastPosition(p.lat, p.lng) }
        }
    }

    fun setFromInputsAndStart() {
        val p = parseLatLon(latLngInput.value)
        if (p == null) geoNotice.value = "Enter valid LAT, LON."
        else startFixed(p)
    }

    fun startFixed(point: GeoPoint) {
        latLngInput.value = "${point.lat}, ${point.lng}"
        viewModelScope.launch { settingsRepository.setLastPosition(point.lat, point.lng) }
        engine.startFixed(point)
    }

    fun canPostNotifications(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** Runs [action], requesting the runtime notification permission first if needed. */
    fun requestNotifIfNeeded(action: () -> Unit) {
        if (canPostNotifications()) {
            action()
        } else {
            pendingAction = action
            _notifRequest.tryEmit(Unit)
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        val action = pendingAction ?: return
        pendingAction = null
        if (granted) action()
    }

    fun stop() = engine.stop()
    fun openInMaps(point: GeoPoint?) = point?.let { SystemSettingsLinks.openInMaps(context, it) }

    // ---- Trip ----
    fun startTrip(start: GeoPoint, end: GeoPoint, durationSec: Int) = engine.startTrip(start, end, durationSec)
    fun pauseTrip() = engine.pauseTrip()
    fun resumeTrip() = engine.resumeTrip()
    fun stopTrip() = engine.stopTrip()

    // ---- Bookmarks ----
    /** Adds a favourite; reports a duplicate location through the snackbar [toast] flow. */
    fun addBookmark(label: String, point: GeoPoint) {
        viewModelScope.launch {
            if (bookmarksRepository.hasAt(point.lat, point.lng)) {
                _toast.tryEmit("Favourite already exists at this location")
                return@launch
            }
            bookmarksRepository.upsert(Bookmark(label = label, lat = point.lat, lng = point.lng))
        }
    }

    fun addCurrentToFavourites() {
        val p = engine.state.value.fixed ?: engine.state.value.current ?: return
        viewModelScope.launch {
            if (bookmarksRepository.hasAt(p.lat, p.lng)) {
                _toast.tryEmit("Favourite already exists at this location")
                return@launch
            }
            bookmarksRepository.upsert(Bookmark(label = "Current position", lat = p.lat, lng = p.lng))
        }
    }

    fun startFixedFromBookmark(b: Bookmark) {
        viewModelScope.launch { bookmarksRepository.markUsed(b.id) }
        startFixed(GeoPoint(b.lat, b.lng))
    }

    fun deleteBookmark(b: Bookmark) = viewModelScope.launch { bookmarksRepository.delete(b) }
    fun deleteBookmarks(ids: List<Long>) = viewModelScope.launch { for (id in ids) bookmarksRepository.deleteById(id) }

    /** Undo for a favourite delete: re-insert as a fresh row. */
    fun undoDeleteBookmark(b: Bookmark) =
        viewModelScope.launch { bookmarksRepository.upsert(b.copy(id = 0)) }
    fun reorderBookmarks(orderedIds: List<Long>) = viewModelScope.launch { bookmarksRepository.reorder(orderedIds) }
    fun renameBookmark(b: Bookmark, label: String) =
        viewModelScope.launch { bookmarksRepository.upsert(b.copy(label = label)) }
    suspend fun importJson(json: String): Int = bookmarksRepository.importJson(json)
    fun exportJson(): String = bookmarksRepository.toJson(bookmarks.value)

    // ---- Settings ----
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    fun setPalette(mode: PaletteMode) = viewModelScope.launch { settingsRepository.setPalette(mode) }
    fun setHaptics(enabled: Boolean) = viewModelScope.launch { settingsRepository.setHaptics(enabled) }
    fun dismissChecklist() = viewModelScope.launch { settingsRepository.setChecklistDismissed(true) }
    fun setProviders(gps: Boolean, network: Boolean) = viewModelScope.launch { settingsRepository.setProviders(gps, network) }
    fun setUpdateFrequency(ms: Long) = viewModelScope.launch { settingsRepository.setUpdateFrequency(ms) }
    fun setJoystickStep(d: Double) = viewModelScope.launch { settingsRepository.setJoystickStep(d) }
    fun setContinueAfterTrip(v: Boolean) = viewModelScope.launch { settingsRepository.setContinueAfterTrip(v) }
    fun setAutoShowJoystick(v: Boolean) = viewModelScope.launch { settingsRepository.setAutoShowJoystick(v) }
    fun setBackupIntervalDays(days: Int) = viewModelScope.launch {
        settingsRepository.setBackupIntervalDays(days)
        backupScheduler.reschedule(settingsRepository.settings)
    }

    /** Validates the chosen folder can be written before persisting it. */
    fun setBackupFolderWithProbe(uri: String) {
        viewModelScope.launch {
            val writable = backupManager.checkWritable(android.net.Uri.parse(uri))
            if (writable) {
                settingsRepository.setBackupFolderUri(uri)
                backupMessage.value = "Backup folder set."
            } else if (uri.contains("%2F")) {
                backupMessage.value = "Emulator limit: pick a top-level folder, not a sub-folder."
            } else {
                backupMessage.value = "This folder isn't writable — pick another."
            }
        }
    }

    /** Runs a backup immediately and reports the result. */
    fun backupNow() {
        viewModelScope.launch {
            val err = backupManager.backupNow()
            backupMessage.value = err ?: "Backed up."
        }
    }
    fun clearBackupMessage() { backupMessage.value = null }

    /** Lists available backup files. */
    suspend fun listBackups(): List<BackupManager.BackupInfo> = backupManager.listBackups()

    /** Restores from a selected backup. */
    fun restoreFromBackup(backupId: String) {
        viewModelScope.launch {
            val result = backupManager.restoreFromBackup(backupId)
            backupMessage.value = result.fold(
                onSuccess = { count -> "Restored $count bookmarks." },
                onFailure = { e -> "Restore failed: ${e.message}" }
            )
        }
    }

    fun persistTripStart(s: String) = viewModelScope.launch { settingsRepository.setTripStart(s) }
    fun persistTripEnd(s: String) = viewModelScope.launch { settingsRepository.setTripEnd(s) }
    fun persistTripDuration(sec: String) = viewModelScope.launch { settingsRepository.setTripDuration(sec.toIntOrNull() ?: 60) }
    fun setFusedGms(v: Boolean) = viewModelScope.launch { settingsRepository.setFusedGms(v) }

    /** Joystick master switch: default off; enabling requires overlay permission. */
    fun toggleJoystick(enabled: Boolean) {
        if (enabled && !SystemSettingsLinks.canDrawOverlays(context)) {
            _overlayRequest.tryEmit(Unit)
            return // stays off until permission granted
        }
        viewModelScope.launch { settingsRepository.setJoystickEnabled(enabled) }
    }

    fun overlayPermissionGranted() {
        viewModelScope.launch { settingsRepository.setJoystickEnabled(true) }
    }
}