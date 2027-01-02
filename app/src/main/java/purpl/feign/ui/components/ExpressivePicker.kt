package purpl.feign.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuItemShapes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import purpl.feign.ui.icons.FeignIcons
import purpl.feign.ui.icons.vector

/**
 * Field-style single-choice picker: a read-only outlined field that opens a
 * menu of [SelectableDropdownMenuItem]s (checkmark on the selection). Used for
 * long or verbose option lists; short canonical choices use segmented buttons.
 */
@Composable
fun <T> ExpressivePickerField(
    label: String,
    value: String,
    options: List<Pair<String, T>>,
    selected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = {
                Icon(
                    FeignIcons.ArrowDropDown.vector(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            modifier = Modifier
                .menuAnchor(type = ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                focusManager.clearFocus()
            },
        ) {
            options.forEach { (optionLabel, option) ->
                SelectableDropdownMenuItem(
                    selected = selected(option),
                    onClick = {
                        onSelect(option)
                        expanded = false
                        focusManager.clearFocus()
                    },
                    text = { Text(optionLabel) },
                    shapes = MenuItemShapes(
                        shape = RoundedCornerShape(12.dp),
                        selectedShape = RoundedCornerShape(12.dp),
                    ),
                )
            }
        }
    }
}