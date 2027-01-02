package purpl.feign.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import purpl.feign.data.model.GeoPoint

/** Parses a "LAT, LON" (or "LAT LON") string; null when invalid or out of range. */
fun parseLatLon(input: String): GeoPoint? {
    // Commas and/or spaces both separate the two values; extra tokens ignored.
    val tokens = input.split(',').flatMap { it.trim().split(Regex("\\s+")) }.filter { it.isNotEmpty() }
    if (tokens.size < 2) return null
    val lat = tokens[0].toDoubleOrNull() ?: return null
    val lng = tokens[1].toDoubleOrNull() ?: return null
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
    return GeoPoint(lat, lng)
}

/** Canonically formats a parsed point as "lat, lng". */
fun formatLatLon(p: GeoPoint): String = "${p.lat}, ${p.lng}"

/** Single field accepting "LAT, LON". */
@Composable
fun LatLonField(
    value: String,
    onValue: (String) -> Unit,
    label: String = "Latitude, Longitude",
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        placeholder = { Text("e.g. 40.7128, -74.0060") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        modifier = modifier,
    )
}