package ba.mojebiljeske.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ba.mojebiljeske.app.R
import ba.mojebiljeske.app.core.NoteSummary
import ba.mojebiljeske.app.data.Prefs

/** Recently deleted: every note can be returned or deleted for good. */
@Composable
fun TrashScreen(
    notes: List<NoteSummary>, prefs: Prefs, onBack: () -> Unit, onOpen: (Long) -> Unit,
    onRestore: (Long) -> Unit, onDelete: (Long) -> Unit, onEmpty: () -> Unit,
) {
    var deleting by remember { mutableStateOf<Long?>(null) }
    var emptying by remember { mutableStateOf(false) }
    Page(R.string.folder_trash, onBack, {
        if (notes.isNotEmpty()) TextButton({ emptying = true }) { Text(stringResource(R.string.empty_trash)) }
    }) { insets ->
        if (notes.isEmpty()) return@Page Empty(R.string.trash_empty)
        val direction = LocalLayoutDirection.current
        LazyColumn(
            contentPadding = PaddingValues(
                insets.calculateStartPadding(direction) + 16.dp, insets.calculateTopPadding(),
                insets.calculateEndPadding(direction) + 16.dp, insets.calculateBottomPadding() + 16.dp,
            ),
        ) {
            item {
                Text(stringResource(R.string.trash_hint), Modifier.padding(4.dp, 4.dp, 4.dp, 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            items(notes, { it.id }) { note ->
                Column(Modifier.animateItem().padding(bottom = 8.dp)) {
                    NoteCard(note, prefs.copy(grid = false), false, onClick = { onOpen(note.id) }, onLongClick = {})
                    Row(Modifier.fillMaxWidth(), Arrangement.End) {
                        TextButton({ onRestore(note.id) }) { Text(stringResource(R.string.restore)) }
                        TextButton({ deleting = note.id }) { Text(stringResource(R.string.delete_forever), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
    @Composable
    fun confirm(dismiss: () -> Unit, action: () -> Unit) = ConfirmDialog(
        stringResource(R.string.delete_forever_title), stringResource(R.string.delete_forever_text), stringResource(R.string.delete_forever), dismiss, action,
    )
    deleting?.let { id -> confirm({ deleting = null }) { onDelete(id) } }
    if (emptying) confirm({ emptying = false }, onEmpty)
}
