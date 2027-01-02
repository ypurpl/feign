package purpl.feign.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "feign_settings")

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Color source: wallpaper-derived dynamic color, or the curated Feign palette. */
enum class PaletteMode(val label: String) { DYNAMIC("Dynamic"), FEIGN("Feign") }

/** User-tunable behavior, persisted via DataStore Preferences. */
data class AppSettings(
    val updateFrequencyMs: Long = 1_000L,
    val joystickStepDegrees: Double = 0.00045, // 50 m
    val continueAfterTrip: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val gpsProvider: Boolean = true,
    val networkProvider: Boolean = true,
    // Single-APK gated fused/GMS mock (off by default).
    val fusedGmsEnabled: Boolean = false,
    // Joystick overlay — defaults OFF; enabling requests SYSTEM_ALERT_WINDOW.
    val joystickEnabled: Boolean = false,
    val autoShowJoystick: Boolean = false,
    // Auto-backup of bookmarks (0 = disabled).
    val backupIntervalDays: Int = 0,
    val backupFolderUri: String? = null,
    val lastBackupAtMs: Long = 0L,
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val tripStart: String? = null,
    val tripEnd: String? = null,
    val tripDurationSec: Int = 60,
    // Favourites sort order (FavouritesSortMode name); persisted so the list survives restarts.
    val favouritesSortMode: String = "CUSTOM",
    // Color source for the theme.
    val palette: PaletteMode = PaletteMode.DYNAMIC,
    // Haptic feedback on taps/toggles.
    val hapticsEnabled: Boolean = true,
    // First-launch setup checklist dismissed.
    val checklistDismissed: Boolean = false,
)

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private object Keys {
        val UPDATE_FREQ = longPreferencesKey("update_frequency_ms")
        val JOYSTICK_STEP = stringPreferencesKey("joystick_step_degrees")
        val CONTINUE_AFTER_TRIP = booleanPreferencesKey("continue_after_trip")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GPS = booleanPreferencesKey("gps_provider")
        val NETWORK = booleanPreferencesKey("network_provider")
        val FUSED_GMS = booleanPreferencesKey("fused_gms")
        val JOYSTICK_ENABLED = booleanPreferencesKey("joystick_enabled")
        val AUTO_SHOW_JOYSTICK = booleanPreferencesKey("auto_show_joystick")
        val BACKUP_INTERVAL_DAYS = intPreferencesKey("backup_interval_days")
        val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at_ms")
        val LAST_LAT = stringPreferencesKey("last_lat")
        val LAST_LNG = stringPreferencesKey("last_lng")
        val TRIP_START = stringPreferencesKey("trip_start")
        val TRIP_END = stringPreferencesKey("trip_end")
        val TRIP_DURATION = intPreferencesKey("trip_duration_sec")
        val FAVOURITES_SORT_MODE = stringPreferencesKey("favourites_sort_mode")
        val PALETTE = stringPreferencesKey("palette")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val CHECKLIST_DISMISSED = booleanPreferencesKey("checklist_dismissed")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            updateFrequencyMs = p[Keys.UPDATE_FREQ] ?: 1_000L,
            joystickStepDegrees = p[Keys.JOYSTICK_STEP]?.toDoubleOrNull() ?: 0.00045,
            continueAfterTrip = p[Keys.CONTINUE_AFTER_TRIP] ?: true,
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: "SYSTEM") }
                .getOrDefault(ThemeMode.SYSTEM),
            gpsProvider = p[Keys.GPS] ?: true,
            networkProvider = p[Keys.NETWORK] ?: true,
            fusedGmsEnabled = p[Keys.FUSED_GMS] ?: false,
            joystickEnabled = p[Keys.JOYSTICK_ENABLED] ?: false,
            autoShowJoystick = p[Keys.AUTO_SHOW_JOYSTICK] ?: false,
            backupIntervalDays = p[Keys.BACKUP_INTERVAL_DAYS] ?: 0,
            backupFolderUri = p[Keys.BACKUP_FOLDER_URI],
            lastBackupAtMs = p[Keys.LAST_BACKUP_AT] ?: 0L,
            lastLat = p[Keys.LAST_LAT]?.toDoubleOrNull(),
            lastLng = p[Keys.LAST_LNG]?.toDoubleOrNull(),
            tripStart = p[Keys.TRIP_START],
            tripEnd = p[Keys.TRIP_END],
            tripDurationSec = p[Keys.TRIP_DURATION] ?: 60,
            favouritesSortMode = p[Keys.FAVOURITES_SORT_MODE] ?: "CUSTOM",
            palette = runCatching { PaletteMode.valueOf(p[Keys.PALETTE] ?: "DYNAMIC") }
                .getOrDefault(PaletteMode.DYNAMIC),
            hapticsEnabled = p[Keys.HAPTICS] ?: true,
            checklistDismissed = p[Keys.CHECKLIST_DISMISSED] ?: false,
        )
    }

    suspend fun setUpdateFrequency(ms: Long) = edit { it[Keys.UPDATE_FREQ] = ms }
    suspend fun setJoystickStep(degrees: Double) = edit { it[Keys.JOYSTICK_STEP] = degrees.toString() }
    suspend fun setContinueAfterTrip(value: Boolean) = edit { it[Keys.CONTINUE_AFTER_TRIP] = value }
    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setProviders(gps: Boolean, network: Boolean) = edit { it[Keys.GPS] = gps; it[Keys.NETWORK] = network }
    suspend fun setFusedGms(enabled: Boolean) = edit { it[Keys.FUSED_GMS] = enabled }
    suspend fun setJoystickEnabled(enabled: Boolean) = edit { it[Keys.JOYSTICK_ENABLED] = enabled }
    suspend fun setAutoShowJoystick(enabled: Boolean) = edit { it[Keys.AUTO_SHOW_JOYSTICK] = enabled }
    suspend fun setBackupIntervalDays(days: Int) = edit { it[Keys.BACKUP_INTERVAL_DAYS] = days }
    suspend fun setBackupFolderUri(uri: String?) = edit {
        if (uri == null) it.remove(Keys.BACKUP_FOLDER_URI) else it[Keys.BACKUP_FOLDER_URI] = uri
    }
    suspend fun setLastBackupAt(ms: Long) = edit { it[Keys.LAST_BACKUP_AT] = ms }
    suspend fun setLastPosition(lat: Double, lng: Double) = edit {
        it[Keys.LAST_LAT] = lat.toString()
        it[Keys.LAST_LNG] = lng.toString()
    }
    suspend fun setTripStart(s: String) = edit { it[Keys.TRIP_START] = s }
    suspend fun setTripEnd(s: String) = edit { it[Keys.TRIP_END] = s }
    suspend fun setTripDuration(sec: Int) = edit { it[Keys.TRIP_DURATION] = sec }
    suspend fun setFavouritesSortMode(mode: String) = edit { it[Keys.FAVOURITES_SORT_MODE] = mode }
    suspend fun setPalette(mode: PaletteMode) = edit { it[Keys.PALETTE] = mode.name }
    suspend fun setHaptics(enabled: Boolean) = edit { it[Keys.HAPTICS] = enabled }
    suspend fun setChecklistDismissed(dismissed: Boolean) = edit { it[Keys.CHECKLIST_DISMISSED] = dismissed }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { prefs -> block(prefs) }
    }
}
