package ba.mojebiljeske.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import ba.mojebiljeske.app.data.Accent
import ba.mojebiljeske.app.data.Mode
import ba.mojebiljeske.app.data.Prefs

@Composable
fun NotesTheme(prefs: Prefs, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    // The size chosen in the app is added to the one chosen in the phone's settings.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * prefs.fontScale)) {
        MaterialTheme(colorsFor(prefs.accent, prefs.isDark(), prefs.mode == Mode.BLACK), content = content)
    }
}

@Composable
fun Prefs.isDark() = when (mode) {
    Mode.SYSTEM -> isSystemInDarkTheme()
    Mode.LIGHT -> false
    Mode.DARK, Mode.BLACK -> true
}

private fun Accent.hueAndSaturation() = when (this) {
    Accent.AMBER -> 40f to 1f
    Accent.OCEAN -> 210f to 0.85f
    Accent.FOREST -> 145f to 0.55f
    Accent.ROSE -> 342f to 0.75f
    Accent.VIOLET -> 265f to 0.65f
    Accent.GRAPHITE -> 215f to 0.1f
}

/** The color that represents an accent in settings. */
fun Accent.sample(): Color = hueAndSaturation().let { (h, s) -> Color.hsl(h, s, 0.55f) }

fun colorsFor(accent: Accent, dark: Boolean, black: Boolean = false): ColorScheme {
    val (hue, strong) = accent.hueAndSaturation()
    fun c(saturation: Float, lightness: Float) = Color.hsl(hue, strong * saturation, lightness)
    if (!dark) return lightColorScheme(
        primary = c(1f, 0.29f), onPrimary = Color.White,
        primaryContainer = c(1f, 0.68f), onPrimaryContainer = c(1f, 0.1f),
        secondary = c(0.4f, 0.3f), onSecondary = Color.White,
        secondaryContainer = c(0.8f, 0.84f), onSecondaryContainer = c(1f, 0.12f),
        tertiary = c(0.6f, 0.3f), onTertiary = Color.White,
        tertiaryContainer = c(0.6f, 0.85f), onTertiaryContainer = c(1f, 0.12f),
        background = c(0.15f, 0.965f), onBackground = c(0.1f, 0.1f),
        surface = c(0.15f, 0.965f), onSurface = c(0.1f, 0.1f),
        surfaceVariant = c(0.15f, 0.9f), onSurfaceVariant = c(0.08f, 0.34f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = c(0.15f, 0.975f),
        surfaceContainer = c(0.15f, 0.945f), surfaceContainerHigh = c(0.15f, 0.925f),
        surfaceContainerHighest = c(0.15f, 0.9f),
        inversePrimary = c(0.85f, 0.7f), surfaceTint = c(1f, 0.29f), outline = c(0.08f, 0.5f), outlineVariant = c(0.1f, 0.82f),
    )
    fun surface(lightness: Float) = c(0.08f, if (black) lightness - 0.06f else lightness)
    return darkColorScheme(
        primary = c(0.85f, 0.7f), onPrimary = c(1f, 0.1f),
        primaryContainer = c(0.85f, 0.6f), onPrimaryContainer = c(1f, 0.08f),
        secondary = c(0.4f, 0.75f), onSecondary = c(1f, 0.1f),
        secondaryContainer = c(0.5f, 0.24f), onSecondaryContainer = c(0.8f, 0.9f),
        tertiary = c(0.6f, 0.75f), onTertiary = c(1f, 0.1f),
        tertiaryContainer = c(0.5f, 0.25f), onTertiaryContainer = c(0.8f, 0.9f),
        background = if (black) Color.Black else surface(0.07f), onBackground = c(0.08f, 0.92f),
        surface = if (black) Color.Black else surface(0.07f), onSurface = c(0.08f, 0.92f),
        surfaceVariant = surface(0.2f), onSurfaceVariant = c(0.08f, 0.72f),
        surfaceContainerLowest = surface(0.135f), surfaceContainerLow = surface(0.11f),
        surfaceContainer = surface(0.13f), surfaceContainerHigh = surface(0.165f),
        surfaceContainerHighest = surface(0.2f),
        inversePrimary = c(1f, 0.29f), surfaceTint = c(0.85f, 0.7f), outline = c(0.08f, 0.55f), outlineVariant = c(0.08f, 0.28f),
    )
}
