package purpl.feign.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import purpl.feign.BuildConfig
import purpl.feign.data.backup.BackupManager
import purpl.feign.data.settings.AppSettings
import purpl.feign.data.settings.PaletteMode
import purpl.feign.data.settings.ThemeMode
import purpl.feign.ui.AppViewModel
import purpl.feign.ui.components.ExpressivePickerField
import purpl.feign.ui.components.LongPressTooltip
import purpl.feign.ui.components.SectionHeader
import purpl.feign.ui.components.feignSnackbar
import purpl.feign.ui.components.rememberTapHaptic
import purpl.feign.ui.icons.FeignIcons
import purpl.feign.ui.icons.vector
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/**
 * Settings: Appearance (theme, palette, haptics), Mocking (providers),
 * Options (update frequency, joystick step, stay-at-end), Joystick,
 * Backup (folder picker + restore), About.
 */
@Composable
fun SettingsScreen(viewModel: AppViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val backupMsg by viewModel.backupMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = feignSnackbar()
    val haptic = rememberTapHaptic(settings.hapticsEnabled)

    LaunchedEffect(backupMsg) {
        val msg = backupMsg
        if (msg != null) {
            snackbar.showSnackbar(msg)
            viewModel.clearBackupMessage()
        }
    }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        val persisted = runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.isSuccess
        if (!persisted) {
            viewModel.backupMessage.value = "Folder selected, but persistent access wasn't granted."
            return@rememberLauncherForActivityResult
        }
        viewModel.setBackupFolderWithProbe(uri.toString())
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(12.dp))

        SectionCard("Appearance", FeignIcons.Palette) {
            ChoiceRow(
                current = settings.themeMode,
                options = ThemeMode.entries.map { it.label to it },
                onSelect = { haptic(); viewModel.setThemeMode(it) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            ChoiceRow(
                current = settings.palette,
                options = PaletteMode.entries.map { it.label to it },
                onSelect = { haptic(); viewModel.setPalette(it) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            SettingSwitch(
                icon = FeignIcons.Vibration,
                label = "Haptics",
                hint = "Vibrate on taps and toggles",
                checked = settings.hapticsEnabled,
                onCheckedChange = { haptic(); viewModel.setHaptics(it) },
            )
        }

        SectionCard("Mocking", FeignIcons.SatelliteAlt) {
            SettingSwitch(
                icon = FeignIcons.GpsFixed,
                label = "GPS provider",
                checked = settings.gpsProvider,
                onCheckedChange = { haptic(); viewModel.setProviders(it, settings.networkProvider) },
            )
            SettingSwitch(
                icon = FeignIcons.Wifi,
                label = "Network provider",
                checked = settings.networkProvider,
                onCheckedChange = { haptic(); viewModel.setProviders(settings.gpsProvider, it) },
            )
            SettingSwitch(
                icon = FeignIcons.Hub,
                label = "Fused (GMS)",
                checked = settings.fusedGmsEnabled,
                onCheckedChange = { haptic(); viewModel.setFusedGms(it) },
            )
        }

        SectionCard("Options", FeignIcons.Tune) {
            // Numeric text entry (precise) + coarse discrete slider persisting only on
            // release + Reset. Material guidance: for a large precise numeric range use a
            // text field; keep the slider coarse and commit on release to avoid per-pixel
            // DataStore writes (the lag).
            NumericSetting(
                label = "Update frequency",
                value = settings.updateFrequencyMs.toInt(),
                range = 100..10000,
                default = 1000,
                unit = " ms",
                steps = 98,
            ) { viewModel.setUpdateFrequency(it.toLong()) }
            NumericSetting(
                label = "Step",
                value = (settings.joystickStepDegrees * 111_000.0).roundToInt(),
                range = 10..1000,
                default = 50,
                unit = " m",
                steps = 98,
            ) { viewModel.setJoystickStep(it / 111_000.0) }
            SettingSwitch(
                icon = FeignIcons.History,
                label = "Stay at end",
                hint = "Keep mocking at the trip's end point",
                checked = settings.continueAfterTrip,
                onCheckedChange = { haptic(); viewModel.setContinueAfterTrip(it) },
            )
        }

        SectionCard("Joystick", FeignIcons.Gamepad) {
            SettingSwitch(
                icon = FeignIcons.Gamepad,
                label = "Show while mocking",
                hint = "Requests overlay permission",
                checked = settings.joystickEnabled,
                onCheckedChange = { haptic(); viewModel.toggleJoystick(it) },
            )
            SettingSwitch(
                icon = FeignIcons.Visibility,
                label = "Auto-show",
                hint = "Show the joystick automatically when mocking starts",
                checked = settings.autoShowJoystick,
                onCheckedChange = { haptic(); viewModel.setAutoShowJoystick(it) },
            )
        }

        BackupSection(viewModel = viewModel, settings = settings, folderLauncher = folderLauncher, haptic = haptic)

        SectionCard("About", FeignIcons.Info) {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "Feign — privacy-first mock location for testing. No INTERNET permission, no telemetry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

// ---- Section scaffolding ----

/** One settings section: Card with a [SectionHeader] title and full-bleed content. */
@Composable
private fun SectionCard(title: String, icon: FeignIcons, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column {
            SectionHeader(
                title = title,
                icon = icon,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
            content()
        }
    }
}

/** Full-bleed switch row: leading icon, label, optional hint, trailing switch; whole row toggles. */
@Composable
private fun SettingSwitch(
    icon: FeignIcons,
    label: String,
    checked: Boolean,
    hint: String? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        leadingContent = {
            Icon(
                icon.vector(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        headlineContent = { Text(label) },
        supportingContent = hint?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
    )
}

/** Canonical short choice list → expressive segmented button row. */
@Composable
private fun <T> ChoiceRow(
    current: T,
    options: List<Pair<String, T>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (label, option) ->
            SegmentedButton(
                selected = option == current,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                label = { Text(label) },
            )
        }
    }
}

/**
 * Numeric setting: precise text entry + coarse discrete slider persisting only on
 * release, with a reset-to-default action.
 */
@Composable
private fun NumericSetting(
    label: String,
    value: Int,
    range: IntRange,
    default: Int,
    unit: String,
    steps: Int,
    onValue: (Int) -> Unit,
) {
    var draft by remember(value) { mutableStateOf(value.toString()) }
    var sliderLocal by remember(value) { mutableStateOf(value.coerceIn(range)) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = {
                    draft = it.filter { c -> c.isDigit() }
                    draft.toIntOrNull()?.coerceAtLeast(range.first)?.let(onValue)
                },
                label = { Text(label) },
                suffix = { Text(unit) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.weight(1f),
            )
            LongPressTooltip("Reset to default") {
                FilledTonalIconButton(
                    onClick = { draft = default.toString(); sliderLocal = default; onValue(default) },
                ) {
                    Icon(FeignIcons.Restore.vector(), contentDescription = "Reset $label")
                }
            }
        }
        Slider(
            value = sliderLocal.toFloat(),
            onValueChange = { sliderLocal = it.toInt().coerceIn(range) },
            onValueChangeFinished = { onValue(sliderLocal) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = steps,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---- Backup ----

private fun compactPath(uri: String): String = runCatching {
    DocumentsContract.getTreeDocumentId(Uri.parse(uri)).replace("%3A", "/").replace("%2F", "/")
}.getOrDefault(uri)

private fun lastBackup(ms: Long): String =
    if (ms <= 0L) "No backup yet"
    else "Last backup: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

/** Interval picker + folder picker + backup-now + restore list, all under one section. */
@Composable
private fun BackupSection(
    viewModel: AppViewModel,
    settings: AppSettings,
    folderLauncher: androidx.activity.result.ActivityResultLauncher<Intent>,
    haptic: () -> Unit,
) {
    val intervalOptions = listOf("Off" to 0, "Daily" to 1, "Every 3 days" to 3, "Weekly" to 7, "Monthly" to 30)
    val intervalLabel = intervalOptions.firstOrNull { it.second == settings.backupIntervalDays }?.first
        ?: "Every ${settings.backupIntervalDays} days"

    SectionCard("Backup", FeignIcons.Folder) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExpressivePickerField(
                label = "Auto-backup",
                value = intervalLabel,
                options = intervalOptions,
                selected = { days -> days == settings.backupIntervalDays },
                onSelect = { haptic(); viewModel.setBackupIntervalDays(it) },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
                        )
                        folderLauncher.launch(intent)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(FeignIcons.Folder.vector(), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Folder")
                }
                Button(
                    onClick = { haptic(); viewModel.backupNow() },
                    enabled = settings.backupFolderUri != null,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(FeignIcons.Save.vector(), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Backup now")
                }
            }

            settings.backupFolderUri?.let {
                Text(
                    "Folder: ${compactPath(it)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                lastBackup(settings.lastBackupAtMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (settings.backupFolderUri != null) {
            RestoreSection(viewModel = viewModel, haptic = haptic)
        }
    }
}

/** Lists available backups; each row asks for confirmation, then restores. */
@Composable
private fun RestoreSection(viewModel: AppViewModel, haptic: () -> Unit) {
    val backups = remember { mutableStateOf<List<BackupManager.BackupInfo>>(emptyList()) }
    LaunchedEffect(Unit) { backups.value = viewModel.listBackups() }

    val list = backups.value
    if (list.isEmpty()) return

    var pending by remember { mutableStateOf<BackupManager.BackupInfo?>(null) }

    Column {
        SectionHeader(
            title = "Restore from backup",
            icon = FeignIcons.History,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
        list.forEach { backup ->
            ListItem(
                leadingContent = {
                    Icon(
                        FeignIcons.Restore.vector(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                headlineContent = { Text(backup.name) },
                supportingContent = {
                    Text(
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                            .format(Date(backup.lastModified)),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { haptic(); pending = backup },
            )
        }
    }

    pending?.let { backup ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Restore favourites?") },
            text = { Text("Replaces current list.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.restoreFromBackup(backup.id)
                    pending = null
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
        )
    }
}