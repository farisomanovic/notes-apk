package ba.mojebiljeske.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import ba.mojebiljeske.app.data.Filter
import ba.mojebiljeske.app.ui.DrawScreen
import ba.mojebiljeske.app.ui.EditorScreen
import ba.mojebiljeske.app.ui.FoldersScreen
import ba.mojebiljeske.app.ui.HomeScreen
import ba.mojebiljeske.app.ui.MainViewModel
import ba.mojebiljeske.app.ui.Message
import ba.mojebiljeske.app.ui.NotesTheme
import ba.mojebiljeske.app.ui.Screen
import ba.mojebiljeske.app.ui.SettingsScreen
import ba.mojebiljeske.app.ui.TrashScreen
import ba.mojebiljeske.app.ui.isDark
import ba.mojebiljeske.app.ui.noteTheme

class MainActivity : ComponentActivity() {
    private val model by viewModels<MainViewModel>()

    private var fontStep = 0

    /**
     * Language and font size are set for the whole activity, so that dialogs and menus have them too.
     * The size chosen in the app is added to the one chosen in the phone's settings.
     */
    override fun attachBaseContext(base: Context) {
        val prefs = base.app.prefs.state.value
        fontStep = prefs.fontStep
        val changes = Configuration().apply {
            fontScale = base.resources.configuration.fontScale * prefs.fontScale
            Language.override(base)?.let(::setLocale)
        }
        super.attachBaseContext(base.createConfigurationContext(changes))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After a rotation the model still has everything. It is new only if the system closed the app.
        if (savedInstanceState != null && !model.started) model.restore(savedInstanceState)
        model.started = true
        setContent { App() }
    }

    override fun onStop() {
        super.onStop()
        model.pause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        model.save(outState)
    }

    @Composable
    private fun App() {
        val prefs by app.prefs.state.collectAsState()
        LaunchedEffect(prefs.fontStep) { if (prefs.fontStep != fontStep) recreate() }
        NotesTheme(prefs) {
            val snackbar = remember { SnackbarHostState() }
            LaunchedEffect(Unit) { model.messages.collect { snackbar.show(it) } }
            BackHandler(model.screens.size > 1) { model.back() }
            // Takes the focus Android gives by itself. Otherwise the search would get it and open the keyboard.
            Box(Modifier.fillMaxSize().focusable()) {
                AnimatedContent(
                    model.screens.last(), transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "screen",
                ) { screen -> Content(screen) }
                // Above the button for a new note.
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 80.dp))
            }

            val top = model.screens.last()
            val keyboard = LocalSoftwareKeyboardController.current
            LaunchedEffect(top) { if (top !is Screen.Editor) keyboard?.hide() }
            SystemBars(if (top is Screen.Editor) noteTheme(top.model.theme).isDark else prefs.isDark())
        }
    }

    @Composable
    private fun Content(screen: Screen) {
        val prefs by app.prefs.state.collectAsState()
        val folders by model.folders.collectAsState()
        when (screen) {
            Screen.Home -> {
                val notes by model.notes.collectAsState()
                val filter by model.filter.collectAsState()
                val query by model.query.collectAsState()
                HomeScreen(
                    notes?.items, folders, prefs, filter, query, model.selected, model.gridState,
                    onFilter = model::show, onQuery = { model.query.value = it }, onSelect = { model.selected = it }, onPrefs = app.prefs::update,
                    onOpen = model::openNote, onNew = model::newNote,
                    onFolders = { model.open(Screen.Folders) }, onSettings = { model.open(Screen.Settings) },
                    onPin = { ids, on -> model.edit { setPinned(ids, on) } }, onMove = { ids, folder -> model.edit { moveToFolder(ids, folder) } },
                    onDelete = model::moveToTrash, onNewFolder = model::addFolder,
                )
            }
            Screen.Folders -> {
                val counts by model.counts.collectAsState()
                FoldersScreen(
                    folders, counts, model::back,
                    onOpen = {
                        if (it == Filter.Trash) model.open(Screen.Trash) else {
                            model.show(it)
                            model.back()
                        }
                    },
                    onAdd = { model.addFolder(it) }, onRename = { id, name -> model.edit { renameFolder(id, name) } },
                    onDelete = model::deleteFolder, onMove = { id, by -> model.edit { moveFolder(id, by) } },
                )
            }
            Screen.Trash -> {
                val notes by model.trash.collectAsState()
                TrashScreen(
                    notes, prefs, model::back, model::openNote, { model.edit { restore(listOf(it)) } },
                    { model.edit { deleteForever(listOf(it)) } }, { model.edit { emptyTrash() } },
                )
            }
            Screen.Settings -> SettingsScreen(
                prefs, Language.current(this), packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(), app.prefs::update,
                { Language.choose(this, it) }, model::export, model::import, model::back,
            )
            is Screen.Editor -> {
                val editor = screen.model
                EditorScreen(
                    editor, folders, model::back, { model.draw(editor, it) }, { model.trashOpenNote(editor) },
                    onRestore = { editor.id?.let { model.edit { restore(listOf(it)) } }; model.back() },
                    onDeleteForever = { editor.id?.let { model.edit { deleteForever(listOf(it)) } }; model.back() },
                    onNewFolder = model::addFolder,
                )
            }
            is Screen.Draw -> DrawScreen(screen.model, { model.finishDrawing(screen, it) }, { model.deleteDrawing(screen) })
        }
    }

    private suspend fun SnackbarHostState.show(message: Message) {
        val text = when (message) {
            is Message.Trashed -> getString(R.string.moved_to_trash)
            is Message.Imported -> resources.getQuantityString(R.plurals.import_done, message.count, message.count)
            Message.ImportFailed -> getString(R.string.import_failed)
            Message.Exported -> getString(R.string.export_done)
            Message.ExportFailed -> getString(R.string.export_failed)
            Message.DrawingFailed -> getString(R.string.drawing_failed)
        }
        val undo = (message as? Message.Trashed)?.let { getString(R.string.undo) }
        if (showSnackbar(text, undo, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed && message is Message.Trashed) {
            model.edit { restore(message.ids) }
        }
    }

    /** Dark icons on light screens and light ones on dark, also when the app or the note differs from the phone. */
    @Composable
    private fun SystemBars(dark: Boolean) = DisposableEffect(dark) {
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, 0x66000000)
        enableEdgeToEdge(style, style)
        onDispose { }
    }
}
