package purpl.feign.ui.settings

import android.net.Uri
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.provider.DocumentsContract
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import purpl.feign.data.settings.ThemeMode
import purpl.feign.ui.AppViewModel
import kotlin.math.roundToInt
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(viewModel: AppViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val backupMsg by viewModel.backupMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(backupMsg) { if (backupMsg != null) { delay(2500); viewModel.clearBackupMessage() } }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        val persisted = runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }.isSuccess
        if (!persisted) {
            viewModel.backupMessage.value = "Folder selected, but persistent access wasn't granted."
            return@rememberLauncherForActivityResult
        }
        viewModel.setBackupFolderWithProbe(uri.toString())
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {

        SectionTitle("Theme")
        ThemePicker(settings.themeMode, viewModel::setThemeMode)

        HorizontalDivider()
        SectionTitle("Mocking")
        SettingSwitch("GPS provider", settings.gpsProvider) { v -> viewModel.setProviders(v, settings.networkProvider) }
        SettingSwitch("Network provider", settings.networkProvider) { v -> viewModel.setProviders(settings.gpsProvider, v) }
        SettingSwitch("Fused (GMS)", settings.fusedGmsEnabled) { viewModel.setFusedGms(it) }

        HorizontalDivider()
        SectionTitle("Options")
        SliderSetting("Update frequency", valueMs = settings.updateFrequencyMs, range = 200.0..10000.0,
            onValue = { viewModel.setUpdateFrequency(it.toLong()) }, fmt = { it.toLong().toString() + " ms" })
        SliderSetting("Step", valueDeg = settings.joystickStepDegrees, range = 0.00005..0.01,
            onValue = { viewModel.setJoystickStep(it) }, fmt = { (it * 111_000.0).roundToInt().toString() + " m" })
        SettingSwitch("Stay at end", settings.continueAfterTrip) { viewModel.setContinueAfterTrip(it) }

        HorizontalDivider()
        SectionTitle("Joystick")
        SettingSwitch("Show while mocking", settings.joystickEnabled, hint = "Requests overlay permission") { viewModel.toggleJoystick(it) }
        SettingSwitch("Auto-show", settings.autoShowJoystick) { viewModel.setAutoShowJoystick(it) }

        HorizontalDivider()
        SectionTitle("Backup")
        BackupIntervalPicker(settings.backupIntervalDays) { viewModel.setBackupIntervalDays(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                )
                folderLauncher.launch(intent)
            }, modifier = Modifier.weight(1f)) {
                Text("Folder")
            }
            Button(onClick = { viewModel.backupNow() }, enabled = settings.backupFolderUri != null, modifier = Modifier.weight(1f)) {
                Text("Backup now")
            }
        }
        settings.backupFolderUri?.let { Text("Folder: ${compactPath(it)}", style = MaterialTheme.typography.bodySmall) }
        backupMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        Text(lastBackup(settings.lastBackupAtMs), style = MaterialTheme.typography.bodySmall)
    }
}

private fun compactPath(uri: String): String = runCatching {
    DocumentsContract.getTreeDocumentId(Uri.parse(uri)).replace("%3A", "/").replace("%2F", "/")
}.getOrDefault(uri)

private fun lastBackup(ms: Long): String =
    if (ms <= 0L) "No backup yet"
    else "Last backup: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(label)
            hint?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderSetting(
    label: String,
    valueMs: Long? = null,
    valueDeg: Double? = null,
    range: ClosedFloatingPointRange<Double>,
    onValue: (Double) -> Unit,
    fmt: (Double) -> String,
) {
    val v = valueMs?.toDouble() ?: valueDeg ?: 0.0
    Column {
        Row {
            Text(label, Modifier.weight(1f))
            Text(fmt(v))
        }
        Slider(value = v.toFloat(), onValueChange = { onValue(it.toDouble()) }, valueRange = range.start.toFloat()..range.endInclusive.toFloat())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemePicker(current: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = current.name, onValueChange = {}, readOnly = true,
            label = { Text("Theme") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ThemeMode.entries.forEach { mode ->
                DropdownMenuItem(text = { Text(mode.name) }, onClick = { onSelect(mode); expanded = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupIntervalPicker(currentDays: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf("Off" to 0, "Daily" to 1, "Every 3 days" to 3, "Weekly" to 7, "Monthly" to 30)
    val label = options.firstOrNull { it.second == currentDays }?.first ?: "Every $currentDays days"
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = label, onValueChange = {}, readOnly = true,
            label = { Text("Auto-backup") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (text, days) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onSelect(days); expanded = false })
            }
        }
    }
}
