package purpl.feign.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The app-wide snackbar host, provided by [purpl.feign.ui.AppRoot]'s Scaffold.
 * Screens report transient feedback through it (geo-intent notices, copy results,
 * backup/import outcomes) instead of Toasts.
 */
val LocalFeignSnackbar = staticCompositionLocalOf<SnackbarHostState> {
    error("LocalFeignSnackbar not provided — content must live under AppRoot's Scaffold.")
}

/** Convenience accessor for [LocalFeignSnackbar]. */
@Composable
fun feignSnackbar(): SnackbarHostState = LocalFeignSnackbar.current