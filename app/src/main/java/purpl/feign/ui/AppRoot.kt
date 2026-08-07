package purpl.feign.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import purpl.feign.ui.home.HomeScreen
import purpl.feign.ui.settings.SettingsScreen
import purpl.feign.ui.trip.TripScreen

private enum class Dest(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    TRIP("Trip", Icons.Filled.Route),
    SETTINGS("Settings", Icons.Filled.Settings),
}

/**
 * Keep-alive tab host (mirrors Mihon's TabNavigator behavior): every screen stays
 * composed, so switching is instant — no re-composition/navigation overhead on each
 * tab press. A short fade signals the change without blocking it.
 */
@Composable
fun AppRoot(viewModel: AppViewModel) {
    var selected by remember { mutableStateOf(Dest.HOME) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Dest.entries.forEach { d ->
                    NavigationBarItem(
                        selected = selected == d,
                        onClick = { selected = d },
                        icon = { Icon(d.icon, contentDescription = d.label) },
                        label = { Text(d.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            Pane(selected == Dest.HOME) { HomeScreen(viewModel) }
            Pane(selected == Dest.TRIP) { TripScreen(viewModel) }
            Pane(selected == Dest.SETTINGS) { SettingsScreen(viewModel) }
        }
    }
}

@Composable
private fun Pane(active: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = active,
        enter = fadeIn(animationSpec = tween(180)),
        exit = fadeOut(animationSpec = tween(120)),
    ) {
        Box(Modifier.fillMaxSize()) { content() }
    }
}
