@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package purpl.feign.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.vectorResource
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.serialization.Serializable
import purpl.feign.ui.components.LocalFeignSnackbar
import purpl.feign.ui.home.HomeScreen
import purpl.feign.ui.icons.FeignIcons
import purpl.feign.ui.icons.vector
import purpl.feign.ui.nav.FeignNavigator
import purpl.feign.ui.nav.rememberUseRail
import purpl.feign.ui.nav.rememberFeignNavigationState
import purpl.feign.ui.settings.SettingsScreen
import purpl.feign.ui.trip.TripScreen

/** Top-level destinations: one back stack each, state retained per stack. */
@Serializable data object Home : NavKey
@Serializable data object Trip : NavKey
@Serializable data object Settings : NavKey

private data class Dest(
    val key: NavKey,
    val label: String,
    val icon: FeignIcons,
)

private val TOP_LEVEL_ROUTES = listOf(
    Dest(Home, "Home", FeignIcons.Home),
    Dest(Trip, "Trip", FeignIcons.Route),
    Dest(Settings, "Settings", FeignIcons.Settings),
)

/**
 * App shell: Navigation 3 with a back stack per top-level destination
 * (Home / Trip / Settings), so per-tab state survives tab switches and
 * process death. Expressive [Scaffold] hosts:
 *  - [NavigationBar] (pill indicator) on compact/medium widths,
 *    [NavigationRail] on expanded (tabletop/foldable landscape),
 *  - the single app-wide [SnackbarHostState], published via [LocalFeignSnackbar]
 *    so every screen reports transient feedback through it (no Toasts).
 */
@Composable
fun AppRoot(viewModel: AppViewModel) {
    val snackbarHostState = remember { SnackbarHostState() }

    // ViewModel-originated notices (toasts, geo-intent results) land here.
    LaunchedEffect(viewModel) {
        launch { viewModel.toast.collect { snackbarHostState.showSnackbar(it) } }
        launch {
            viewModel.geoNotice.collectLatest { notice ->
                if (notice != null) {
                    snackbarHostState.showSnackbar(notice)
                    viewModel.clearGeoNotice()
                }
            }
        }
    }

    CompositionLocalProvider(LocalFeignSnackbar provides snackbarHostState) {
        val navigationState = rememberFeignNavigationState(
            startRoute = Home,
            topLevelRoutes = TOP_LEVEL_ROUTES.map { it.key }.toSet(),
        )
        val navigator = remember { FeignNavigator(navigationState) }
        val entryProvider = entryProvider {
            entry<Home> { HomeScreen(viewModel, navigator.reselectEvents) }
            entry<Trip> { TripScreen(viewModel) }
            entry<Settings> { SettingsScreen(viewModel) }
        }
        val rail = rememberUseRail()

        Scaffold(
            contentWindowInsets = WindowInsets(0.dp),
            bottomBar = {
                if (!rail) {
                    NavigationBar {
                        TOP_LEVEL_ROUTES.forEach { dest ->
                            NavigationBarItem(
                                selected = dest.key == navigationState.topLevelRoute,
                                onClick = dropUnlessResumed { navigator.navigate(dest.key) },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon.vector(),
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label) },
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Row(Modifier.fillMaxSize()) {
                if (rail) {
                    NavigationRail {
                        TOP_LEVEL_ROUTES.forEach { dest ->
                            NavigationRailItem(
                                selected = dest.key == navigationState.topLevelRoute,
                                onClick = dropUnlessResumed { navigator.navigate(dest.key) },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon.vector(),
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label) },
                            )
                        }
                    }
                }
                Box(Modifier.padding(innerPadding).fillMaxSize()) {
                    NavDisplay(
                        entries = navigationState.toDecoratedEntries(entryProvider),
                        onBack = { navigator.goBack() },
                        transitionSpec = {
                            // Expressive scene change: new screen scales up from a
                            // hint smaller, old fades out — the Android 17 feel.
                            (fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.96f)) togetherWith
                                fadeOut(tween(160))
                        },
                        popTransitionSpec = {
                            fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                        },
                        predictivePopTransitionSpec = {
                            EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished
                        },
                    )
                }
            }
        }
    }
}

