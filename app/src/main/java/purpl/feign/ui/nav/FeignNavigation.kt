package purpl.feign.ui.nav

import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavKeySerializer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import purpl.feign.ui.Home

/**
 * Navigation 3 state with one back stack per top-level destination
 * (the multiple-back-stacks recipe): tab state (scroll position, text
 * input, edit mode) survives tab switches and process death.
 *
 * Follows the "exit through home" pattern — [Home]'s entries are always
 * first, so the system back gesture always lands back on Home before
 * leaving the app.
 */
class FeignNavigationState(
    val startRoute: NavKey,
    topLevelRoute: MutableState<NavKey>,
    val backStacks: Map<NavKey, NavBackStack<NavKey>>,
) {

    /** The currently selected top-level destination. */
    var topLevelRoute: NavKey by topLevelRoute
        internal set

    /** Decorate every stack's entries with state holders, keep only the stacks in use. */
    @Composable
    fun toDecoratedEntries(
        entryProvider: (NavKey) -> NavEntry<NavKey>,
    ): List<NavEntry<NavKey>> {
        val decoratedEntries = backStacks.mapValues { (_, stack) ->
            val decorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
                rememberViewModelStoreNavEntryDecorator<NavKey>(),
            )
            rememberDecoratedNavEntries(
                backStack = stack,
                entryDecorators = decorators,
                entryProvider = entryProvider,
            )
        }
        return getTopLevelRoutesInUse()
            .flatMap { decoratedEntries[it] ?: emptyList() }
    }

    /**
     * Stacks currently rendered: always the start route (exit through home)
     * plus at most one other top-level route.
     */
    private fun getTopLevelRoutesInUse(): List<NavKey> =
        if (topLevelRoute == startRoute) {
            listOf(startRoute)
        } else {
            listOf(startRoute, topLevelRoute)
        }
}

/** Handles forward/back/reselect events by mutating [FeignNavigationState]. */
class FeignNavigator(private val state: FeignNavigationState) {

    private val _reselectEvents = MutableSharedFlow<NavKey>(extraBufferCapacity = 1)

    /** Emits when an already-selected tab is tapped (e.g. scroll-to-top). */
    val reselectEvents = _reselectEvents.asSharedFlow()

    fun navigate(route: NavKey) {
        if (route in state.backStacks.keys) {
            state.topLevelRoute = route
        } else {
            state.backStacks[state.topLevelRoute]?.add(route)
        }
    }

    fun onReselect(route: NavKey) {
        _reselectEvents.tryEmit(route)
    }

    fun goBack() {
        val currentStack = state.backStacks[state.topLevelRoute] ?: return
        val currentRoute = currentStack.last()
        if (currentRoute == state.topLevelRoute) {
            // At the base of this tab: exit through the start route.
            state.topLevelRoute = state.startRoute
        } else {
            currentStack.removeLastOrNull()
        }
    }
}

/** Remember a [NavKey] that persists config changes and process death. */
@Composable
fun rememberNavKey(initialKey: NavKey): MutableState<NavKey> {
    return rememberSerializable(stateSerializer = NavKeySerializer()) {
        androidx.compose.runtime.mutableStateOf(initialKey)
    }
}

@Composable
fun rememberFeignNavigationState(
    startRoute: NavKey,
    topLevelRoutes: Set<NavKey>,
): FeignNavigationState {
    val topLevelRoute = rememberNavKey(startRoute)
    val backStacks = topLevelRoutes.associateWith { key -> rememberNavBackStack(key) }
    return remember(startRoute, topLevelRoutes) {
        FeignNavigationState(startRoute, topLevelRoute, backStacks)
    }
}

/** True on expanded widths (tablets, foldable landscape, desktop): use a rail. */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun rememberUseRail(): Boolean {
    val activity = LocalActivity.current ?: return false
    return calculateWindowSizeClass(activity).widthSizeClass == WindowWidthSizeClass.Expanded
}