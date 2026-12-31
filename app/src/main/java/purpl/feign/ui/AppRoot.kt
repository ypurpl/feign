@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import purpl.feign.ui.components.LocalFeignSnackbar
import purpl.feign.ui.home.HomeScreen
import purpl.feign.ui.settings.SettingsScreen
import purpl.feign.ui.trip.TripScreen

private enum class Dest(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    TRIP("Trip", Icons.Filled.Route),
    SETTINGS("Settings", Icons.Filled.Settings),
}

/**
 * App shell: one [Scaffold] hosting the whole app —
 *  - [TopAppBar] titled with the active destination,
 *  - an expressive [ShortNavigationBar] (pill indicator) as the bottom bar,
 *  - the single app-wide [SnackbarHost], published via [LocalFeignSnackbar] so
 *    every screen reports transient feedback through it (no Toasts).
 *
 * Keep-alive tab host (mirrors Mihon's TabNavigator behavior): every screen stays
 * composed, so switching is instant — no re-composition/navigation overhead on each
 * tab press. A short fade signals the change without blocking it.
 */
@Composable
fun AppRoot(viewModel: AppViewModel) {
    var selected by rememberSaveable { mutableStateOf(Dest.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    CompositionLocalProvider(LocalFeignSnackbar provides snackbarHostState) {
        Scaffold(
            topBar = { TopAppBar(title = { Text(selected.label) }) },
            bottomBar = {
                ShortNavigationBar {
                    Dest.entries.forEach { dest ->
                        ShortNavigationBarItem(
                            selected = selected == dest,
                            onClick = { selected = dest },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { padding ->
            Box(Modifier.padding(padding)) {
                Pane(selected == Dest.HOME) { HomeScreen(viewModel) }
                Pane(selected == Dest.TRIP) { TripScreen(viewModel) }
                Pane(selected == Dest.SETTINGS) { SettingsScreen(viewModel) }
            }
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