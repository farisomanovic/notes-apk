package ba.mojebiljeske.app.ui

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import ba.mojebiljeske.app.R

/** [LINES] run under the text, so the editor draws them itself. The others are a background. */
enum class Pattern { NONE, LINES, SQUARES, DOTS }

/** Look of a single note. [key] is stored with the note, so it must never change. */
data class NoteTheme(
    val key: String,
    @StringRes val name: Int,
    val top: Color,
    val bottom: Color,
    val text: Color,
    val accent: Color,
    val pattern: Pattern = Pattern.NONE,
) {
    val isDark get() = top.luminance() < 0.3f
    val onAccent get() = if (accent.luminance() > 0.35f) Color.Black else Color.White
    val highlight get() = if (isDark) Color(0x80C79100) else Color(0x99FFD740)
    val line get() = accent.copy(alpha = 0.28f)
}

private fun theme(key: String, name: Int, top: Long, text: Long, accent: Long, pattern: Pattern = Pattern.NONE, bottom: Long = top) =
    NoteTheme(key, name, Color(top), Color(bottom), Color(text), Color(accent), pattern)

/** All themes except the default one, which follows the app. */
private val themes = listOf(
    theme("paper", R.string.theme_paper, 0xFFFFFBEF, 0xFF3A3226, 0xFFA8763E, Pattern.LINES),
    theme("squared", R.string.theme_squared, 0xFFFBFDFF, 0xFF1F2D3D, 0xFF3D7CB8, Pattern.SQUARES),
    theme("dots", R.string.theme_dots, 0xFFFAF8F5, 0xFF2E2A27, 0xFF8A6D5A, Pattern.DOTS),
    theme("sun", R.string.theme_sun, 0xFFFFF0B8, 0xFF3D3000, 0xFF946800),
    theme("rose", R.string.theme_rose, 0xFFFFE1E6, 0xFF4A1C27, 0xFFB83B5E),
    theme("mint", R.string.theme_mint, 0xFFDCF5E6, 0xFF12382A, 0xFF1F7F5C),
    theme("sky", R.string.theme_sky, 0xFFDCEEFF, 0xFF10304D, 0xFF2269AB),
    theme("lavender", R.string.theme_lavender, 0xFFECE4FF, 0xFF2D1F52, 0xFF6B4BB8),
    theme("sunset", R.string.theme_sunset, 0xFFFFE3C2, 0xFF4A2318, 0xFFB54A2E, bottom = 0xFFFFC9D2),
    theme("kraft", R.string.theme_kraft, 0xFFDDC3A0, 0xFF3B2815, 0xFF7A4A1E),
    theme("forest", R.string.theme_forest, 0xFF1E3A2F, 0xFFE3F0E8, 0xFF8FD1AE, bottom = 0xFF142820),
    theme("night", R.string.theme_night, 0xFF1B2340, 0xFFE6E9F5, 0xFFA5B4F5, bottom = 0xFF0E1224),
)

/** An unknown key, for example from a newer version of the app, gives the default theme. */
@Composable
fun noteTheme(key: String): NoteTheme = themes.firstOrNull { it.key == key } ?: defaultTheme()

/** Keys of all themes in the order they are offered. */
val ThemeKeys = listOf("") + themes.map { it.key }

@Composable
private fun defaultTheme(): NoteTheme {
    val c = MaterialTheme.colorScheme
    return NoteTheme("", R.string.theme_default, c.surfaceContainerLowest, c.surfaceContainerLowest, c.onSurface, c.primary)
}

/** Paints the background of a note. */
fun Modifier.noteBackground(theme: NoteTheme, drawLines: Boolean = false) = drawBehind {
    drawRect(Brush.verticalGradient(listOf(theme.top, theme.bottom)))
    val step = 22.dp.toPx()
    val thin = 0.8.dp.toPx()
    fun horizontal() {
        var y = step
        while (y < size.height) {
            drawLine(theme.line, Offset(0f, y), Offset(size.width, y), thin)
            y += step
        }
    }
    when (theme.pattern) {
        Pattern.NONE -> Unit
        Pattern.LINES -> if (drawLines) horizontal()
        Pattern.SQUARES -> {
            horizontal()
            var x = step
            while (x < size.width) {
                drawLine(theme.line, Offset(x, 0f), Offset(x, size.height), thin)
                x += step
            }
        }
        Pattern.DOTS -> {
            val area = size
            val dots = buildList {
                var y = step / 2
                while (y < area.height) {
                    var x = step / 2
                    while (x < area.width) {
                        add(Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
            drawPoints(dots, PointMode.Points, theme.accent.copy(alpha = 0.35f), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
