package purpl.feign.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Tap/toggle haptic that respects the user's [purpl.feign.data.settings.AppSettings.hapticsEnabled]
 * setting. Call the returned lambda from click handlers.
 */
@Composable
fun rememberTapHaptic(enabled: Boolean): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(enabled) {
        {
            if (enabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
}

/** Stronger confirmation haptic (start/stop, trip start, destructive actions). */
@Composable
fun rememberConfirmHaptic(enabled: Boolean): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(enabled) {
        {
            if (enabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
}