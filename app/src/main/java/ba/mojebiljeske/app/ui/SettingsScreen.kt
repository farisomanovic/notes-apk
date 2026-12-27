package ba.mojebiljeske.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ba.mojebiljeske.app.Language
import ba.mojebiljeske.app.R
import ba.mojebiljeske.app.data.Accent
import ba.mojebiljeske.app.data.Mode
import ba.mojebiljeske.app.data.Prefs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: Prefs, language: String, version: String, onPrefs: (Prefs.() -> Prefs) -> Unit, onLanguage: (String) -> Unit,
    onExport: (android.net.Uri) -> Unit, onImport: (android.net.Uri) -> Unit, onBack: () -> Unit,
) = Page(R.string.settings, onBack) { insets ->
    Column(Modifier.verticalScroll(rememberScrollState()).padding(insets).padding(20.dp, 0.dp, 20.dp, 24.dp)) {
        Section(R.string.appearance)
        Label(R.string.mode)
        Choice(Mode.entries, prefs.mode, {
            when (it) {
                Mode.SYSTEM -> R.string.mode_system
                Mode.LIGHT -> R.string.mode_light
                Mode.DARK -> R.string.mode_dark
                Mode.BLACK -> R.string.mode_black
            }
        }) { onPrefs { copy(mode = it) } }
        Label(R.string.app_color)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Accent.entries.forEach { accent -> AccentDot(accent, accent == prefs.accent) { onPrefs { copy(accent = accent) } } }
        }
        FontSize(prefs.fontStep) { onPrefs { copy(fontStep = it) } }

        Section(R.string.display)
        DisplayOptions(prefs, onPrefs)
        Label(R.string.new_note_theme)
        NoteThemeRow(prefs.noteTheme, PaddingValues(0.dp)) { onPrefs { copy(noteTheme = it) } }

        Section(R.string.language)
        // Names of languages are always written in that language.
        val system = stringResource(R.string.language_system)
        SegmentedChoice(Language.tags, language, { if (it == "en") "English" else if (it == "bs") "Bosanski" else system }, onLanguage)

        Section(R.string.backup)
        Text(stringResource(R.string.backup_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val export = rememberLauncherForActivityResult(CreateDocument("application/zip")) { it?.let(onExport) }
        val import = rememberLauncherForActivityResult(OpenDocument()) { it?.let(onImport) }
        FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
            Button({ export.launch("notes-${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())}.zip") }) { Text(stringResource(R.string.export_backup)) }
            // Some file managers do not recognize zip files, so everything is offered.
            OutlinedButton({ import.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }) { Text(stringResource(R.string.import_backup)) }
        }

        Section(R.string.about)
        Text(stringResource(R.string.about_text, version), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** How notes look in the list. Shown in settings and on the main screen. */
@Composable
fun DisplayOptions(prefs: Prefs, onPrefs: (Prefs.() -> Prefs) -> Unit) = Column {
    Label(R.string.display)
    Choice(listOf(true, false), prefs.grid, { if (it) R.string.view_grid else R.string.view_list }) { onPrefs { copy(grid = it) } }
    if (prefs.grid) {
        Label(R.string.columns)
        SegmentedChoice(listOf(2, 3), prefs.columns, { "$it" }) { onPrefs { copy(columns = it) } }
    }
    CountSlider(R.string.title_lines, prefs.titleLines, 1..4) { onPrefs { copy(titleLines = it) } }
    CountSlider(R.string.content_lines, prefs.contentLines, 0..10) { onPrefs { copy(contentLines = it) } }
    if (prefs.grid) Text(stringResource(R.string.content_lines_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        Modifier.fillMaxWidth().toggleable(prefs.showDate, role = Role.Switch) { onPrefs { copy(showDate = it) } }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.show_date), Modifier.weight(1f))
        Switch(prefs.showDate, null)
    }
}

@Composable
private fun Section(title: Int) = Text(
    stringResource(title), Modifier.padding(top = 28.dp, bottom = 4.dp),
    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium,
)

@Composable
private fun Label(text: Int) = Text(stringResource(text), Modifier.padding(top = 12.dp, bottom = 8.dp))

@Composable
private fun <T> Choice(options: List<T>, current: T, label: (T) -> Int, onChoose: (T) -> Unit) {
    val names = options.associateWith { stringResource(label(it)) }
    SegmentedChoice(options, current, { names.getValue(it) }, onChoose)
}

@Composable
private fun <T> SegmentedChoice(options: List<T>, current: T, label: (T) -> String, onChoose: (T) -> Unit) =
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, option ->
            SegmentedButton(option == current, { onChoose(option) }, SegmentedButtonDefaults.itemShape(i, options.size), icon = {}) {
                Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

@Composable
private fun CountSlider(label: Int, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val name = stringResource(label)
    Row(Modifier.padding(top = 12.dp)) {
        Text(name, Modifier.weight(1f))
        Text("$value", color = MaterialTheme.colorScheme.primary)
    }
    Slider(
        value.toFloat(), { if (it.roundToInt() != value) onChange(it.roundToInt()) }, Modifier.semantics { contentDescription = name },
        valueRange = range.first.toFloat()..range.last.toFloat(), steps = range.last - range.first - 1,
    )
}

@Composable
private fun FontSize(step: Int, onChange: (Int) -> Unit) {
    val names = listOf(R.string.font_1, R.string.font_2, R.string.font_3, R.string.font_4, R.string.font_5)
    // Applied when the finger is lifted. Otherwise the slider would change size and move away under the finger.
    var position by remember(step) { mutableFloatStateOf(step.toFloat()) }
    val label = stringResource(R.string.font_size)
    val name = stringResource(names[position.roundToInt()])
    Row(Modifier.padding(top = 16.dp)) {
        Text(label, Modifier.weight(1f))
        Text(name, color = MaterialTheme.colorScheme.primary)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("A", Modifier.width(24.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        Slider(
            position, { position = it }, Modifier.weight(1f).semantics { contentDescription = label; stateDescription = name },
            valueRange = 0f..4f, steps = 3, onValueChangeFinished = { onChange(position.roundToInt()) },
        )
        Text("A", Modifier.width(32.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun AccentDot(accent: Accent, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(
        when (accent) {
            Accent.AMBER -> R.string.accent_amber
            Accent.OCEAN -> R.string.accent_ocean
            Accent.FOREST -> R.string.accent_forest
            Accent.ROSE -> R.string.accent_rose
            Accent.VIOLET -> R.string.accent_violet
            Accent.GRAPHITE -> R.string.accent_graphite
        }
    )
    Box(
        Modifier.size(48.dp).clip(CircleShape).selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name }
            .border(if (selected) 3.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onSurface else accent.sample().copy(alpha = 0f), CircleShape)
            .padding(6.dp).clip(CircleShape).background(accent.sample())
    )
}
