@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package purpl.feign.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import purpl.feign.data.settings.PaletteMode
import purpl.feign.data.settings.ThemeMode

// Expressive shapes: large, soft, playful mixed radii.
private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(topStart = 18.dp, topEnd = 14.dp, bottomEnd = 18.dp, bottomStart = 14.dp),
    medium = RoundedCornerShape(topStart = 26.dp, topEnd = 18.dp, bottomEnd = 26.dp, bottomStart = 18.dp),
    large = RoundedCornerShape(32.dp),
    extraLarge = RoundedCornerShape(topStart = 48.dp, topEnd = 24.dp, bottomEnd = 48.dp, bottomStart = 24.dp),
)

// Expressive typography: bigger, bolder, tighter leading.
private val ExpressiveTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 64.sp, lineHeight = 64.sp),
    displayMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 54.sp, lineHeight = 58.sp),
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 46.sp, lineHeight = 50.sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 25.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 24.sp, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.4.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
)

/**
 * The curated "Feign" palette: electric indigo primary with teal + magenta
 * accents — the Android 17 look for devices whose wallpaper colors feel flat.
 */
private val FeignLight = ColorScheme(
    primary = Color(0xFF4F44E0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2DFFF),
    onPrimaryContainer = Color(0xFF170065),
    inversePrimary = Color(0xFFBFC2FF),
    secondary = Color(0xFF00696E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF9CF1F6),
    onSecondaryContainer = Color(0xFF002022),
    tertiary = Color(0xFF984061),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD9E2),
    onTertiaryContainer = Color(0xFF3E001D),
    background = Color(0xFFFEFBFF),
    onBackground = Color(0xFF1B1B1F),
    surface = Color(0xFFFEFBFF),
    onSurface = Color(0xFF1B1B1F),
    surfaceVariant = Color(0xFFE3E1EC),
    onSurfaceVariant = Color(0xFF46464F),
    surfaceBright = Color(0xFFFEFBFF),
    surfaceDim = Color(0xFFDBD9DD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAF8FD),
    surfaceContainer = Color(0xFFF3F3FA),
    surfaceContainerHigh = Color(0xFFEDECF3),
    surfaceContainerHighest = Color(0xFFE7E7EE),
    surfaceTint = Color(0xFF4F44E0),
    inverseSurface = Color(0xFF303034),
    inverseOnSurface = Color(0xFFF2F0F4),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF777780),
    outlineVariant = Color(0xFFC7C5D0),
    scrim = Color(0xFF000000),
)

private val FeignDark = ColorScheme(
    primary = Color(0xFFBFC2FF),
    onPrimary = Color(0xFF212EA8),
    primaryContainer = Color(0xFF393BC0),
    onPrimaryContainer = Color(0xFFE0DFFF),
    inversePrimary = Color(0xFF4F44E0),
    secondary = Color(0xFF80D5DB),
    onSecondary = Color(0xFF003739),
    secondaryContainer = Color(0xFF004F52),
    onSecondaryContainer = Color(0xFF9CF1F6),
    tertiary = Color(0xFFEFB8C8),
    onTertiary = Color(0xFF4E2536),
    tertiaryContainer = Color(0xFF6B2D48),
    onTertiaryContainer = Color(0xFFFFD9E2),
    background = Color(0xFF1B1B1F),
    onBackground = Color(0xFFE4E2E6),
    surface = Color(0xFF1B1B1F),
    onSurface = Color(0xFFE4E2E6),
    surfaceVariant = Color(0xFF46464F),
    onSurfaceVariant = Color(0xFFC7C5D0),
    surfaceBright = Color(0xFF414145),
    surfaceDim = Color(0xFF1B1B1F),
    surfaceContainerLowest = Color(0xFF151519),
    surfaceContainerLow = Color(0xFF1F1F23),
    surfaceContainer = Color(0xFF232327),
    surfaceContainerHigh = Color(0xFF2D2D31),
    surfaceContainerHighest = Color(0xFF38383C),
    surfaceTint = Color(0xFFBFC2FF),
    inverseSurface = Color(0xFFE4E2E6),
    inverseOnSurface = Color(0xFF303034),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF91909A),
    outlineVariant = Color(0xFF46464F),
    scrim = Color(0xFF000000),
)

/**
 * Feign's Material 3 Expressive theme.
 *
 * Color: wallpaper-derived dynamic color by default, or the curated [FeignLight]/
 * [FeignDark] scheme when the user picks the Feign palette. Expressive shapes,
 * typography and motion come from [MaterialExpressiveTheme], which the M3
 * components in this app consult for their expressive variants.
 */
@Composable
fun FeignTheme(
    themeMode: ThemeMode,
    palette: PaletteMode = PaletteMode.DYNAMIC,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val colors = when (palette) {
        PaletteMode.DYNAMIC ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        PaletteMode.FEIGN -> if (dark) FeignDark else FeignLight
    }

    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        shapes = ExpressiveShapes,
        typography = ExpressiveTypography,
        content = content,
    )
}