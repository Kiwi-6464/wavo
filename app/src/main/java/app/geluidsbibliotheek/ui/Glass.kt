package app.geluidsbibliotheek.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** True when the current theme is dark; glass looks different on a light background. */
@Composable
fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * The app's backdrop: a calm base with two soft colour glows, so the glass panels on top have
 * something to pick up. Text never sits on the glows directly, only on panels or the plain base.
 */
@Composable
fun GlassBackground(content: @Composable BoxScope.() -> Unit) {
    val dark = isDarkTheme()
    val base = MaterialTheme.colorScheme.background
    // Neutral glows only: a soft light from the top left, a cool grey haze at the bottom right.
    val glowA = if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.9f)
    val glowB = if (dark) Color(0xFF8A8F99).copy(alpha = 0.12f) else Color(0xFF9A9AA4).copy(alpha = 0.22f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(base)
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(glowA, Color.Transparent), Offset(0f, 0f), size.maxDimension * 0.7f))
                drawRect(
                    Brush.radialGradient(
                        listOf(glowB, Color.Transparent),
                        Offset(size.width, size.height * 0.85f),
                        size.maxDimension * 0.75f,
                    ),
                )
            },
    ) {
        // A plain Box sets no text colour; without this, text would fall back to black on the dark theme.
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}

/** A frosted panel: a light see-through fill with a thin bright edge. */
@Composable
fun Modifier.glass(shape: Shape = MaterialTheme.shapes.large): Modifier {
    val dark = isDarkTheme()
    val fill = if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.62f)
    val edge = if (dark) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f)))
    } else {
        Brush.linearGradient(listOf(Color.White, Color.White.copy(alpha = 0.3f)))
    }
    return this
        .clip(shape)
        .background(fill, shape)
        .border(1.dp, edge, shape)
}

/** Background for bottom sheets: mostly solid, so text on it stays easy to read. */
@Composable
fun sheetColor(): Color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.97f)
