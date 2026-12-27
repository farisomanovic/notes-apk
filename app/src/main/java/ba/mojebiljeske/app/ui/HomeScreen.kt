package ba.mojebiljeske.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ba.mojebiljeske.app.R
import ba.mojebiljeske.app.core.Folder
import ba.mojebiljeske.app.core.NoteSummary
import ba.mojebiljeske.app.core.SortBy
import ba.mojebiljeske.app.data.Filter
import ba.mojebiljeske.app.data.Prefs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    notes: List<NoteSummary>?, folders: List<Folder>, prefs: Prefs, filter: Filter, query: String, selected: Set<Long>,
    gridState: LazyGridState,
    onFilter: (Filter) -> Unit, onQuery: (String) -> Unit, onSelect: (Set<Long>) -> Unit, onPrefs: (Prefs.() -> Prefs) -> Unit,
    onOpen: (Long) -> Unit, onNew: () -> Unit, onFolders: () -> Unit, onSettings: () -> Unit,
    onPin: (Set<Long>, Boolean) -> Unit, onMove: (Set<Long>, Long?) -> Unit, onDelete: (Set<Long>) -> Unit,
    onNewFolder: (String, (Long) -> Unit) -> Unit,
) {
    val list = notes.orEmpty()
    // Notes that disappeared from the list in the meantime do not count.
    val chosen = list.filter { it.id in selected }
    val ids = chosen.map { it.id }.toSet()
    var display by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }

    BackHandler(query.isNotEmpty()) { onQuery("") }
    BackHandler(ids.isNotEmpty()) { onSelect(emptySet()) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        floatingActionButton = {
            if (ids.isEmpty()) FloatingActionButton(onNew, shape = CircleShape) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.new_note)) }
        },
    ) { insets ->
        val direction = LocalLayoutDirection.current
        Column(Modifier.padding(insets.calculateStartPadding(direction), insets.calculateTopPadding(), insets.calculateEndPadding(direction))) {
            if (ids.isEmpty()) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchField(query, onQuery, Modifier.weight(1f))
                    IconAction(R.drawable.ic_settings, R.string.settings, onClick = onSettings)
                }
            } else {
                Row(Modifier.padding(horizontal = 4.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val unpin = chosen.all { it.pinned }
                    IconAction(R.drawable.ic_close, R.string.cancel_selection) { onSelect(emptySet()) }
                    Text(stringResource(R.string.selected_count, ids.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconAction(R.drawable.ic_select_all, R.string.select_all) { onSelect(list.map { it.id }.toSet()) }
                    IconAction(R.drawable.ic_push_pin, if (unpin) R.string.unpin else R.string.pin) { onPin(ids, !unpin); onSelect(emptySet()) }
                    IconAction(R.drawable.ic_drive_file_move, R.string.move_to_folder) { moving = true }
                    IconAction(R.drawable.ic_delete, R.string.delete) { onDelete(ids); onSelect(emptySet()) }
                }
            }
            if (query.isBlank()) FolderBar(folders, filter, onFilter, onFolders)
            Row(Modifier.padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (notes == null) "" else pluralStringResource(R.plurals.notes_count, list.size, list.size),
                    Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
                )
                SortMenu(prefs, onPrefs)
                IconAction(R.drawable.ic_tune, R.string.display) { display = true }
            }
            if (notes != null && list.isEmpty()) Empty(if (query.isBlank()) R.string.no_notes else R.string.nothing_found)
            else LazyVerticalGrid(
                if (prefs.grid) GridCells.Fixed(prefs.columns) else GridCells.Fixed(1),
                Modifier.fillMaxSize(), gridState,
                PaddingValues(16.dp, 4.dp, 16.dp, insets.calculateBottomPadding() + 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(list, { it.id }) { note ->
                    fun toggle() = onSelect(if (note.id in ids) ids - note.id else ids + note.id)
                    NoteCard(note, prefs, note.id in ids, Modifier.animateItem(), { if (ids.isEmpty()) onOpen(note.id) else toggle() }, ::toggle)
                }
            }
        }
    }

    if (display) ModalBottomSheet({ display = false }) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) { DisplayOptions(prefs, onPrefs) }
    }
    if (moving) FolderPicker(folders, { moving = false }, onNewFolder) { onMove(ids, it); onSelect(emptySet()) }
}

@Composable
fun Empty(text: Int) = Box(Modifier.fillMaxSize().padding(bottom = 96.dp), Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppIcon(R.drawable.ic_description, Modifier.size(56.dp), MaterialTheme.colorScheme.outline)
        Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    Row(
        modifier.clip(CircleShape).background(colors.surfaceContainerHigh).heightIn(min = 48.dp).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(R.drawable.ic_search, tint = colors.onSurfaceVariant)
        Box(Modifier.weight(1f).padding(horizontal = 12.dp), Alignment.CenterStart) {
            if (query.isEmpty()) Text(stringResource(R.string.search), color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Keeps its own text: the state above updates a moment later, which would confuse the keyboard.
            var text by remember { mutableStateOf(query) }
            if (query.isEmpty() && text.isNotEmpty()) text = ""
            BasicTextField(
                text, { text = it; onQuery(it) }, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
        }
        if (query.isNotEmpty()) IconAction(R.drawable.ic_close, R.string.clear_search) { onQuery(""); focus.clearFocus() }
    }
}

@Composable
private fun FolderBar(folders: List<Folder>, filter: Filter, onFilter: (Filter) -> Unit, onFolders: () -> Unit) =
    Row(Modifier.padding(start = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onFolders) { Icon(painterResource(R.drawable.ic_folder), stringResource(R.string.folders)) }
        LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable
            fun chip(name: String, target: Filter) =
                FilterChip(filter == target, { onFilter(target) }, { Text(name, maxLines = 1) }, shape = CircleShape)
            item { chip(stringResource(R.string.folder_all), Filter.All) }
            items(folders, { it.id }) { chip(it.name, Filter.InFolder(it.id)) }
            item { chip(stringResource(R.string.folder_uncategorized), Filter.Uncategorized) }
        }
    }

val SortBy.label
    get() = when (this) {
        SortBy.MODIFIED -> R.string.sort_modified
        SortBy.CREATED -> R.string.sort_created
        SortBy.TITLE -> R.string.sort_title
    }

@Composable
private fun SortMenu(prefs: Prefs, onPrefs: (Prefs.() -> Prefs) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }) {
        Text(stringResource(prefs.sortBy.label), style = MaterialTheme.typography.labelLarge)
        AppIcon(if (prefs.ascending) R.drawable.ic_arrow_upward else R.drawable.ic_arrow_downward, Modifier.padding(start = 4.dp).size(18.dp))
    }
    DropdownMenu(open, { open = false }) {
        @Composable
        fun row(text: Int, on: Boolean, change: Prefs.() -> Prefs) = DropdownMenuItem(
            text = { Text(stringResource(text)) },
            leadingIcon = { if (on) AppIcon(R.drawable.ic_check) },
            onClick = { open = false; onPrefs(change) },
        )
        SortBy.entries.forEach { by -> row(by.label, prefs.sortBy == by) { copy(sortBy = by) } }
        HorizontalDivider()
        row(R.string.ascending, prefs.ascending) { copy(ascending = true) }
        row(R.string.descending, !prefs.ascending) { copy(ascending = false) }
    }
}
