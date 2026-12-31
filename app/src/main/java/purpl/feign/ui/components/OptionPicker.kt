package purpl.feign.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Field-style trigger for single-choice selection: a read-only [OutlinedTextField]
 * that opens a scrollable [RadioOptionDialog]. Used where the option list can be
 * long (favourites) or verbose (backup intervals); short canonical choices use
 * `SegmentedButton` instead (Settings → Theme).
 */
@Composable
fun <T> OptionPickerField(
    label: String,
    value: String,
    options: List<Pair<String, T>>,
    selected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        label = { Text(label) },
        trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
        modifier = modifier.clickable { open = true },
    )
    if (open) {
        RadioOptionDialog(
            title = label,
            options = options,
            selected = selected,
            onSelect = { onSelect(it); open = false },
            onDismiss = { open = false },
        )
    }
}

/**
 * M3 dialog holding a scrollable list of [RadioOptionRow]s. Selecting a row (or its
 * radio) invokes [onSelect]; the caller decides whether to dismiss.
 */
@Composable
fun <T> RadioOptionDialog(
    title: String?,
    options: List<Pair<String, T>>,
    selected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = title?.let { { Text(it) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { (label, value) ->
                    RadioOptionRow(label = label, selected = selected(value), onClick = { onSelect(value) })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/**
 * A single radio row — shared by [RadioOptionDialog] and the QS trip dialog's
 * inline start/end pickers.
 */
@Composable
fun RadioOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp))
    }
}