package ba.mojebiljeske.app.ui

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import ba.mojebiljeske.app.R
import ba.mojebiljeske.app.app
import ba.mojebiljeske.app.core.BlockType
import ba.mojebiljeske.app.core.Folder
import ba.mojebiljeske.app.core.Style
import ba.mojebiljeske.app.editor.EditorModel
import ba.mojebiljeske.app.editor.EditorView
import ba.mojebiljeske.app.editor.Look

@Composable
fun EditorScreen(
    model: EditorModel,
    folders: List<Folder>,
    onBack: () -> Unit,
    onDraw: (String?) -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    onNewFolder: (String, (Long) -> Unit) -> Unit,
) {
    val theme = noteTheme(model.theme)
    val context = LocalContext.current
    var pickTheme by remember { mutableStateOf(false) }
    var pickFolder by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalContentColor provides theme.text) {
        Column(Modifier.fillMaxSize().noteBackground(theme).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(R.drawable.ic_arrow_back, R.string.back, onClick = onBack)
                Spacer(Modifier.weight(1f))
                if (model.readOnly) {
                    TextButton(onRestore) { Text(stringResource(R.string.restore), color = theme.accent) }
                    TextButton({ confirmDelete = true }) { Text(stringResource(R.string.delete_forever), color = theme.accent) }
                } else {
                    IconAction(R.drawable.ic_undo, R.string.undo, enabled = model.canUndo, onClick = model::undo)
                    IconAction(R.drawable.ic_redo, R.string.redo, enabled = model.canRedo, onClick = model::redo)
                    IconAction(R.drawable.ic_palette, R.string.note_theme) { pickTheme = true }
                    EditorMenu(model.pinned, model::togglePinned, { pickFolder = true }, onDelete)
                }
            }

            val density = LocalDensity.current
            val look = remember(theme, density) {
                Look(theme.text.toArgb(), theme.accent.toArgb(), theme.onAccent.toArgb(), theme.highlight.toArgb(), with(density) { 17.sp.toPx() })
            }
            val ruling = if (theme.pattern == Pattern.LINES) theme.line.toArgb() else 0
            val info = DateUtils.formatDateTime(
                context, model.modified,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR,
            ) + "  ·  " + (folders.firstOrNull { it.id == model.folderId }?.name ?: stringResource(R.string.folder_uncategorized))
            AndroidView(
                factory = {
                    EditorView(it, it.app.drawings).also { view ->
                        view.setLook(look, ruling)
                        view.tag = look to ruling
                        model.attach(view)
                        // A new note is ready for typing at once.
                        if (model.id == null) view.post {
                            view.body.requestFocus()
                            view.showKeyboard()
                        }
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                update = { view ->
                    if (view.tag != look to ruling) {
                        view.setLook(look, ruling)
                        view.tag = look to ruling
                    }
                    view.info.text = info
                    view.body.onDrawing = { if (!model.readOnly) onDraw(it) }
                },
                onRelease = model::detach,
            )
            if (!model.readOnly) FormatBar(model, theme) { onDraw(null) }
        }
    }

    if (pickTheme) ThemeSheet(model.theme, { pickTheme = false }, model::chooseTheme)
    if (pickFolder) FolderPicker(folders, { pickFolder = false }, onNewFolder, model::chooseFolder)
    if (confirmDelete) ConfirmDialog(
        stringResource(R.string.delete_forever_title), stringResource(R.string.delete_forever_text),
        stringResource(R.string.delete_forever), { confirmDelete = false }, onDeleteForever,
    )
}

@Composable
private fun EditorMenu(pinned: Boolean, onPin: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    IconAction(R.drawable.ic_more_vert, R.string.more) { open = true }
    DropdownMenu(open, { open = false }) {
        @Composable
        fun item(@DrawableRes icon: Int, @StringRes text: Int, action: () -> Unit) = DropdownMenuItem(
            text = { Text(stringResource(text)) },
            leadingIcon = { AppIcon(icon) },
            onClick = { open = false; action() },
        )
        item(R.drawable.ic_push_pin, if (pinned) R.string.unpin else R.string.pin, onPin)
        item(R.drawable.ic_drive_file_move, R.string.move_to_folder, onMove)
        item(R.drawable.ic_delete, R.string.delete, onDelete)
    }
}

/** Formatting buttons above the keyboard. Scrolls sideways. */
@Composable
private fun FormatBar(model: EditorModel, theme: NoteTheme, onDraw: () -> Unit) {
    val format = model.format
    Row(
        Modifier.fillMaxWidth().background(theme.accent.copy(alpha = 0.1f)).horizontalScroll(rememberScrollState()).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        @Composable
        fun button(on: Boolean, @StringRes label: Int, onClick: () -> Unit, content: @Composable () -> Unit) {
            val name = stringResource(label)
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (on) theme.accent else theme.accent.copy(alpha = 0f))
                    .toggleable(on, role = Role.Switch) { onClick() }
                    .semantics { contentDescription = name },
                Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides if (on) theme.onAccent else theme.text, content = content)
            }
        }

        @Composable
        fun block(type: BlockType, @DrawableRes icon: Int, @StringRes label: Int) =
            button(format.block == type, label, { model.format { toggleBlock(type) } }) { AppIcon(icon) }

        @Composable
        fun style(style: Int, @DrawableRes icon: Int, @StringRes label: Int) =
            button(format.mask and style != 0, label, { model.format { toggleStyle(style) } }) { AppIcon(icon) }

        @Composable
        fun header(type: BlockType, text: String, @StringRes label: Int) =
            button(format.block == type, label, { model.format { toggleBlock(type) } }) { Text(text, fontWeight = FontWeight.Bold) }

        block(BlockType.CHECK, R.drawable.ic_check_box, R.string.checklist)
        button(false, R.string.draw, onDraw) { AppIcon(R.drawable.ic_gesture) }
        style(Style.BOLD, R.drawable.ic_format_bold, R.string.bold)
        style(Style.ITALIC, R.drawable.ic_format_italic, R.string.italic)
        style(Style.UNDERLINE, R.drawable.ic_format_underlined, R.string.underline)
        style(Style.HIGHLIGHT, R.drawable.ic_border_color, R.string.highlight)
        style(Style.STRIKE, R.drawable.ic_strikethrough_s, R.string.strikethrough)
        header(BlockType.H1, "H1", R.string.header_1)
        header(BlockType.H2, "H2", R.string.header_2)
        header(BlockType.H3, "H3", R.string.header_3)
        block(BlockType.BULLET, R.drawable.ic_format_list_bulleted, R.string.bulleted_list)
        block(BlockType.NUMBER, R.drawable.ic_format_list_numbered, R.string.numbered_list)
        block(BlockType.QUOTE, R.drawable.ic_format_quote, R.string.quote)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeSheet(current: String, onDismiss: () -> Unit, onChoose: (String) -> Unit) = ModalBottomSheet(onDismiss) {
    Text(stringResource(R.string.note_theme), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleMedium)
    NoteThemeRow(current, PaddingValues(20.dp, 16.dp), onChoose)
}

/** Small pages to choose a note theme from. */
@Composable
fun NoteThemeRow(current: String, padding: PaddingValues, onChoose: (String) -> Unit) =
    LazyRow(contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(ThemeKeys) { key -> ThemeSample(key, key == current) { onChoose(key) } }
    }

@Composable
private fun ThemeSample(key: String, selected: Boolean, onClick: () -> Unit) {
    val theme = noteTheme(key)
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.width(76.dp).selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(76.dp).clip(shape).noteBackground(theme, drawLines = true)
                .border(if (selected) 3.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, shape),
            Alignment.Center,
        ) { Text("Aa", color = theme.text, style = MaterialTheme.typography.titleLarge) }
        Text(stringResource(theme.name), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Dialog for choosing where notes go. Null means uncategorized. */
@Composable
fun FolderPicker(folders: List<Folder>, onDismiss: () -> Unit, onNewFolder: (String, (Long) -> Unit) -> Unit, onChoose: (Long?) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    if (creating) return FolderNameDialog(R.string.new_folder, "", folders.map { it.name }, onDismiss) { onNewFolder(it, onChoose) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move_to_folder)) },
        text = {
            LazyColumn {
                @Composable
                fun row(@DrawableRes icon: Int, text: String, action: () -> Unit) = Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = action).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(icon)
                    Text(text, style = MaterialTheme.typography.bodyLarge)
                }
                item { row(R.drawable.ic_add, stringResource(R.string.new_folder)) { creating = true } }
                item { row(R.drawable.ic_description, stringResource(R.string.folder_uncategorized)) { onDismiss(); onChoose(null) } }
                items(folders, { it.id }) { folder -> row(R.drawable.ic_folder, folder.name) { onDismiss(); onChoose(folder.id) } }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
