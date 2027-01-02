package purpl.feign.ui.qsdialog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import purpl.feign.core.engine.MockEngine
import purpl.feign.data.bookmarks.Bookmark
import purpl.feign.data.bookmarks.BookmarksRepository
import purpl.feign.data.model.GeoPoint
import purpl.feign.data.settings.PaletteMode
import purpl.feign.data.settings.SettingsRepository
import purpl.feign.data.settings.ThemeMode
import purpl.feign.ui.components.LongPressTooltip
import purpl.feign.ui.components.formatLatLon
import purpl.feign.ui.icons.FeignIcons
import purpl.feign.ui.icons.vector
import purpl.feign.ui.theme.FeignTheme
import javax.inject.Inject

/**
 * The favourites tile's popup: a full opaque Expressive card (the window is
 * transparent, so the card *is* the surface) listing every favourite — "Last used"
 * first when present, then the top three with a "Show more" expander.
 * Tap a row = start mocking at that point and close. Data access stays here
 * (bookmarks repository + DataStore last-used), same as before the redesign.
 */
@AndroidEntryPoint
class FavouritesTileActivity : ComponentActivity() {

    @Inject lateinit var engine: MockEngine
    @Inject lateinit var repository: BookmarksRepository
    @Inject lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var bookmarks by remember { mutableStateOf<List<Bookmark>>(emptyList()) }
            var lastUsed by remember { mutableStateOf<GeoPoint?>(null) }
            var palette by remember { mutableStateOf(PaletteMode.DYNAMIC) }
            var loaded by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                bookmarks = repository.getAll()
                val prefs = settingsRepository.settings.first()
                palette = prefs.palette
                if (prefs.lastLat != null && prefs.lastLng != null) {
                    lastUsed = GeoPoint(prefs.lastLat, prefs.lastLng)
                }
                loaded = true
            }

            FeignTheme(ThemeMode.SYSTEM, palette) {
                if (loaded) {
                    FavouritesDialogContent(
                        bookmarks = bookmarks,
                        lastUsed = lastUsed,
                        onStart = { point ->
                            engine.startFixed(point)
                            finish()
                        },
                        onClose = { finish() },
                    )
                }
            }
        }
    }
}

@Composable
private fun FavouritesDialogContent(
    bookmarks: List<Bookmark>,
    lastUsed: GeoPoint?,
    onStart: (GeoPoint) -> Unit,
    onClose: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val visible = if (expanded) bookmarks else bookmarks.take(3)
    val hiddenCount = bookmarks.size - visible.size

    Surface(
        modifier = Modifier.widthIn(max = 480.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        FeignIcons.Place.vector(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("Favourites", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Tap a place to start mocking",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LongPressTooltip("Close") {
                    FilledTonalIconButton(onClick = onClose) {
                        Icon(FeignIcons.Close.vector(), contentDescription = "Close")
                    }
                }
            }

            lastUsed?.let { p ->
                FavouriteRow(
                    icon = FeignIcons.History,
                    title = "Last used",
                    subtitle = formatLatLon(p),
                    rowColor = MaterialTheme.colorScheme.secondaryContainer,
                    chipColor = MaterialTheme.colorScheme.primary,
                    chipContentColor = MaterialTheme.colorScheme.onPrimary,
                ) { onStart(p) }
            }

            visible.forEach { b ->
                FavouriteRow(
                    icon = FeignIcons.Place,
                    title = b.label,
                    subtitle = formatLatLon(GeoPoint(b.lat, b.lng)),
                    rowColor = MaterialTheme.colorScheme.surfaceContainer,
                    chipColor = MaterialTheme.colorScheme.primaryContainer,
                    chipContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) { onStart(GeoPoint(b.lat, b.lng)) }
            }

            if (bookmarks.size > 3) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (expanded) "Show less" else "Show $hiddenCount more",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        FeignIcons.ExpandMore.vector(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(if (expanded) 180f else 0f),
                    )
                }
            }

            if (bookmarks.isEmpty() && lastUsed == null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        FeignIcons.Place.vector(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "No favourites yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Add some in the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** One favourite row: icon chip + label + coords + play affordance; tap starts mocking. */
@Composable
private fun FavouriteRow(
    icon: FeignIcons,
    title: String,
    subtitle: String,
    rowColor: Color,
    chipColor: Color,
    chipContentColor: Color,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = rowColor),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(chipColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon.vector(),
                    contentDescription = null,
                    tint = chipContentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                FeignIcons.PlayArrow.vector(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}