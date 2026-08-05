package purpl.feign.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import purpl.feign.data.settings.ThemeMode
import purpl.feign.data.settings.AppSettings

private val LightColors = lightColorScheme(
    primary = Color(0xFF1D6EE9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E2FF),
    onPrimaryContainer = Color(0xFF00194A),
    secondaryContainer = Color(0xFFDDE2F8),
    surfaceContainer = Color(0xFFF0F1FA),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA9C6FF),
    onPrimary = Color(0xFF002F6E),
    primaryContainer = Color(0xFF00469A),
    onPrimaryContainer = Color(0xFFD7E2FF),
)

/** Expressive-friendly shapes (large, capsule-ish radii) — Sat around M3 baseline. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val ExpressiveTypography = androidx.compose.material3.Typography(
    // keep the M3 default scale, tuned slightly larger for an expressive feel
)

@Composable
fun FeignTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val colors = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        @Suppress("DEPRECATION")
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) DarkColors else LightColors

    MaterialTheme(
        colorScheme = colors,
        typography = ExpressiveTypography,
        shapes = AppShapes,
        content = content,
    )
}
