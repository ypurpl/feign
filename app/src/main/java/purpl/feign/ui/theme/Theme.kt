@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package purpl.feign.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import purpl.feign.data.settings.AppSettings
import purpl.feign.data.settings.ThemeMode

// Vivid, non-dynamic expressive palette — unmistakably different on any device.
private val ExpressiveLight = lightColorScheme(
    primary = Color(0xFF7B00E0), onPrimary = Color.White,
    primaryContainer = Color(0xFFEBDCFF), onPrimaryContainer = Color(0xFF240043),
    secondary = Color(0xFF00A86B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFB7F5DC), onSecondaryContainer = Color(0xFF004732),
    tertiary = Color(0xFFFF2E88), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD9E8), onTertiaryContainer = Color(0xFF3A0000),
    background = Color(0xFFFFF8FE), surface = Color(0xFFFFF8FE),
    surfaceContainer = Color(0xFFF3E7FD), surfaceContainerHigh = Color(0xFFEDDBFB),
    error = Color(0xFFB3261E),
)

private val ExpressiveDark = darkColorScheme(
    primary = Color(0xFFD2B0FF), onPrimary = Color(0xFF3D0070),
    primaryContainer = Color(0xFF5C00A3), onPrimaryContainer = Color(0xFFEBDCFF),
    secondary = Color(0xFF7BE8C2), onSecondary = Color(0xFF003824),
    secondaryContainer = Color(0xFF005039), onSecondaryContainer = Color(0xFFB7F5DC),
    tertiary = Color(0xFFFF9DC4), onTertiary = Color(0xFF56002E),
    tertiaryContainer = Color(0xFF7D003E), onTertiaryContainer = Color(0xFFFFD9E8),
    background = Color(0xFF17131B), surface = Color(0xFF17131B),
    surfaceContainer = Color(0xFF211C24), surfaceContainerHigh = Color(0xFF2C2631),
    error = Color(0xFFFFB4AB),
)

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

@Composable
fun FeignTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colors = if (dark) ExpressiveDark else ExpressiveLight

    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        shapes = ExpressiveShapes,
        typography = ExpressiveTypography,
        content = content,
    )
}
