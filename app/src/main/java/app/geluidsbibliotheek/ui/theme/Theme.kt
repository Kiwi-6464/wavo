package app.geluidsbibliotheek.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp

// Wavo's palette: black, greys and white only, like smoked glass. Every text/background pair meets
// WCAG AA (most reach AAA). Dynamic (wallpaper) colours are left out so the look stays the same.

private val LightColors = lightColorScheme(
    primary = Color(0xFF111114),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2E2E6),
    onPrimaryContainer = Color(0xFF111114),
    secondary = Color(0xFF4A4A50),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E0E4),
    onSecondaryContainer = Color(0xFF1A1A1E),
    background = Color(0xFFF4F4F6),
    onBackground = Color(0xFF111114),
    surface = Color(0xFFF4F4F6),
    onSurface = Color(0xFF111114),
    surfaceVariant = Color(0xFFE6E6EA),
    onSurfaceVariant = Color(0xFF4E4E55), // 7.6:1 on the background
    surfaceContainer = Color(0xFFECECEF),
    surfaceContainerHigh = Color(0xFFE4E4E8),
    outline = Color(0xFF8A8A92),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF2F2F4),
    onPrimary = Color(0xFF0B0B0D),
    primaryContainer = Color(0xFF2A2A2E),
    onPrimaryContainer = Color(0xFFF2F2F4),
    secondary = Color(0xFFBDBDC2),
    onSecondary = Color(0xFF0B0B0D),
    secondaryContainer = Color(0xFF26262A),
    onSecondaryContainer = Color(0xFFEDEDF0),
    background = Color(0xFF0B0B0D),
    onBackground = Color(0xFFF2F2F4),
    surface = Color(0xFF0B0B0D),
    onSurface = Color(0xFFF2F2F4),
    surfaceVariant = Color(0xFF1C1C20),
    onSurfaceVariant = Color(0xFFA8A8B0), // 8:1 on the background
    surfaceContainer = Color(0xFF161619),
    surfaceContainerHigh = Color(0xFF202024),
    outline = Color(0xFF6E6E76),
    error = Color(0xFFFF8A80),
)

// One calm type family (the system sans), no extra-heavy weights: semi-bold headings with slightly
// tighter spacing, regular body text. Sizes stay in sp, so they follow the phone's text size setting.
private val Sans = FontFamily.SansSerif
private val BaseTypography = Typography()
private val WavoTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = Sans),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = Sans),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = Sans),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = Sans, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = Sans, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = Sans, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = Sans, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = Sans, fontWeight = FontWeight.Medium),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = Sans, fontWeight = FontWeight.Medium),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = Sans),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = Sans),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = Sans),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = Sans, fontWeight = FontWeight.Medium),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = Sans),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = Sans),
)

private val WavoShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(28.dp),
)

/** Graphite, like the logo: used behind white text (at least 12:1). */
val LogoGradient = Brush.linearGradient(listOf(Color(0xFF3A3A40), Color(0xFF111114)))

/**
 * Cover tones for sounds: different greys, so each sound is still recognisable. All are dark enough
 * for a white icon on top (at least 4.5:1).
 */
private val CoverColors = listOf(
    Color(0xFF5E5E66) to Color(0xFF1C1C20),
    Color(0xFF4A4F57) to Color(0xFF15171B),
    Color(0xFF6A6A6A) to Color(0xFF262626),
    Color(0xFF55525A) to Color(0xFF1A181D),
    Color(0xFF4D5552) to Color(0xFF161A18),
    Color(0xFF5A5650) to Color(0xFF1D1B18),
    Color(0xFF3F3F46) to Color(0xFF0E0E10),
)

private fun coverPair(id: Long) = CoverColors[Math.floorMod(id, CoverColors.size.toLong()).toInt()]

fun coverColor(id: Long): Color = coverPair(id).first

/** Two-tone cover; both colours keep a white icon above 4.5:1. */
fun coverBrush(id: Long): Brush = coverPair(id).let { (a, b) -> Brush.linearGradient(listOf(a, b)) }

/** [themeMode] is "system", "light" or "dark". */
@Composable
fun GeluidsTheme(themeMode: String, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = WavoTypography,
        shapes = WavoShapes,
        content = content,
    )
}
