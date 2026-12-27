package ba.mojebiljeske.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ba.mojebiljeske.app.R
import ba.mojebiljeske.app.app
import ba.mojebiljeske.app.core.NoteSummary
import ba.mojebiljeske.app.core.SortBy
import ba.mojebiljeske.app.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A note in the list: a square in the grid, a row in the list. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteCard(note: NoteSummary, prefs: Prefs, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    val theme = noteTheme(note.theme)
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth()
            .then(if (prefs.grid) Modifier.aspectRatio(1f) else Modifier)
            .clip(shape).noteBackground(theme, drawLines = true)
            .border(if (selected) 3.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.5f), shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { this.selected = selected }
            .padding(14.dp),
        Arrangement.spacedBy(4.dp),
    ) {
        val preview = note.preview.trim()
        if (note.title.isNotBlank()) Text(
            note.title, color = theme.text, maxLines = prefs.titleLines, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
        )
        val showContent = prefs.contentLines > 0 || note.title.isBlank()
        if (showContent) {
            if (preview.isNotEmpty()) Text(
                preview, if (prefs.grid) Modifier.weight(1f, fill = note.drawing == null) else Modifier,
                color = theme.text.copy(alpha = 0.8f), maxLines = prefs.contentLines.coerceAtLeast(1), overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (note.drawing != null) Thumbnail(note.drawing, if (prefs.grid) Modifier.weight(1f) else Modifier.height(120.dp))
        }
        // Keeps the date at the bottom of the square when nothing else fills it.
        if (prefs.grid && (!showContent || preview.isEmpty() && note.drawing == null)) Spacer(Modifier.weight(1f))
        if (prefs.showDate || note.pinned) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (prefs.showDate) shortDate(if (prefs.sortBy == SortBy.CREATED) note.created else note.modified) else "",
                Modifier.weight(1f), color = theme.text.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium, maxLines = 1,
            )
            if (note.pinned) AppIcon(R.drawable.ic_push_pin, Modifier.size(16.dp), theme.accent)
        }
    }
}

@Composable
private fun Thumbnail(id: String, modifier: Modifier) {
    val drawings = LocalContext.current.app.drawings
    val picture by produceState<ImageBitmap?>(null, id) { value = withContext(Dispatchers.IO) { drawings.bitmap(id)?.asImageBitmap() } }
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))) {
        picture?.let { Image(it, stringResource(R.string.drawing), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
