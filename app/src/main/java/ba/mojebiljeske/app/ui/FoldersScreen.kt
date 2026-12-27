package ba.mojebiljeske.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ba.mojebiljeske.app.R
import ba.mojebiljeske.app.core.Folder
import ba.mojebiljeske.app.data.Counts
import ba.mojebiljeske.app.data.Filter

/** All, Uncategorized and Recently deleted are always here. The user's folders can be changed and ordered. */
@Composable
fun FoldersScreen(
    folders: List<Folder>, counts: Counts, onBack: () -> Unit, onOpen: (Filter) -> Unit,
    onAdd: (String) -> Unit, onRename: (Long, String) -> Unit, onDelete: (Long) -> Unit, onMove: (Long, Int) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Folder?>(null) }
    var deleting by remember { mutableStateOf<Folder?>(null) }

    Page(R.string.folders, onBack, { IconAction(R.drawable.ic_add, R.string.new_folder) { creating = true } }) { padding ->
        LazyColumn(contentPadding = padding) {
            item { FolderRow(R.drawable.ic_description, stringResource(R.string.folder_all), counts.all, { onOpen(Filter.All) }) }
            item { FolderRow(R.drawable.ic_description, stringResource(R.string.folder_uncategorized), counts.uncategorized, { onOpen(Filter.Uncategorized) }) }
            item { HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            itemsIndexed(folders, { _, f -> f.id }) { i, folder ->
                FolderRow(R.drawable.ic_folder, folder.name, folder.count, { onOpen(Filter.InFolder(folder.id)) }, Modifier.animateItem()) {
                    IconAction(R.drawable.ic_arrow_upward, R.string.move_up, enabled = i > 0) { onMove(folder.id, -1) }
                    IconAction(R.drawable.ic_arrow_downward, R.string.move_down, enabled = i < folders.lastIndex) { onMove(folder.id, 1) }
                    IconAction(R.drawable.ic_edit, R.string.rename_folder) { renaming = folder }
                    IconAction(R.drawable.ic_delete, R.string.delete) { deleting = folder }
                }
            }
            item { FolderRow(R.drawable.ic_add, stringResource(R.string.new_folder), null, { creating = true }) }
            item { HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            item { FolderRow(R.drawable.ic_delete, stringResource(R.string.folder_trash), counts.trash, { onOpen(Filter.Trash) }) }
        }
    }

    val names = folders.map { it.name }
    if (creating) FolderNameDialog(R.string.new_folder, "", names, { creating = false }, onAdd)
    renaming?.let { f -> FolderNameDialog(R.string.rename_folder, f.name, names, { renaming = null }) { onRename(f.id, it) } }
    deleting?.let { f ->
        ConfirmDialog(
            stringResource(R.string.delete_folder_title, f.name), stringResource(R.string.delete_folder_text),
            stringResource(R.string.delete), { deleting = null },
        ) { onDelete(f.id) }
    }
}

@Composable
private fun FolderRow(
    icon: Int, name: String, count: Int?, onClick: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {},
) = Row(
    modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp).padding(start = 20.dp, end = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    AppIcon(icon, tint = MaterialTheme.colorScheme.primary)
    Row(Modifier.weight(1f).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        if (count != null) Text("$count", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    actions()
}
