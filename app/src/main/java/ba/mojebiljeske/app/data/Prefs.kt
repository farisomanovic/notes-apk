package ba.mojebiljeske.app.data

import android.content.Context
import androidx.core.content.edit
import ba.mojebiljeske.app.core.SortBy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Mode { SYSTEM, LIGHT, DARK, BLACK }
enum class Accent { AMBER, OCEAN, FOREST, ROSE, VIOLET, GRAPHITE }

data class Prefs(
    val mode: Mode = Mode.SYSTEM,
    val accent: Accent = Accent.AMBER,
    /** Position of the font size slider, 0 to 4. 2 is normal. */
    val fontStep: Int = 2,
    val grid: Boolean = true,
    val columns: Int = 2,
    val titleLines: Int = 1,
    val contentLines: Int = 5,
    val showDate: Boolean = true,
    val sortBy: SortBy = SortBy.MODIFIED,
    val ascending: Boolean = false,
    /** Theme for new notes. */
    val noteTheme: String = "",
) {
    val fontScale get() = FONT_SCALES[fontStep]

    companion object {
        val FONT_SCALES = listOf(0.8f, 0.9f, 1f, 1.2f, 1.4f)
    }
}

class PrefsStore(context: Context) {
    private val file = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Prefs> = _state

    fun update(change: Prefs.() -> Prefs) {
        val p = _state.value.change()
        _state.value = p
        file.edit {
            putString("mode", p.mode.name)
            putString("accent", p.accent.name)
            putInt("fontStep", p.fontStep)
            putBoolean("grid", p.grid)
            putInt("columns", p.columns)
            putInt("titleLines", p.titleLines)
            putInt("contentLines", p.contentLines)
            putBoolean("showDate", p.showDate)
            putString("sortBy", p.sortBy.name)
            putBoolean("ascending", p.ascending)
            putString("noteTheme", p.noteTheme)
        }
    }

    private fun load(): Prefs {
        val d = Prefs()
        return Prefs(
            mode = enum("mode", d.mode),
            accent = enum("accent", d.accent),
            fontStep = file.getInt("fontStep", d.fontStep).coerceIn(0, 4),
            grid = file.getBoolean("grid", d.grid),
            columns = file.getInt("columns", d.columns).coerceIn(2, 3),
            titleLines = file.getInt("titleLines", d.titleLines).coerceIn(1, 4),
            contentLines = file.getInt("contentLines", d.contentLines).coerceIn(0, 10),
            showDate = file.getBoolean("showDate", d.showDate),
            sortBy = enum("sortBy", d.sortBy),
            ascending = file.getBoolean("ascending", d.ascending),
            noteTheme = file.getString("noteTheme", null) ?: d.noteTheme,
        )
    }

    private inline fun <reified T : Enum<T>> enum(key: String, default: T): T =
        enumValues<T>().firstOrNull { it.name == file.getString(key, null) } ?: default
}
