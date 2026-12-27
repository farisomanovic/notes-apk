package ba.mojebiljeske.app.ui

import android.app.Application
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ba.mojebiljeske.app.app
import ba.mojebiljeske.app.core.Doc
import ba.mojebiljeske.app.core.Folder
import ba.mojebiljeske.app.core.NoteSummary
import ba.mojebiljeske.app.core.Sketch
import ba.mojebiljeske.app.core.SortBy
import ba.mojebiljeske.app.core.sorted
import ba.mojebiljeske.app.data.Counts
import ba.mojebiljeske.app.data.Filter
import ba.mojebiljeske.app.data.Note
import ba.mojebiljeske.app.data.Repository
import ba.mojebiljeske.app.editor.EditorModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Home : Screen
    data object Folders : Screen
    data object Trash : Screen
    data object Settings : Screen
    class Editor(val model: EditorModel) : Screen
    class Draw(val model: DrawModel, val editor: EditorModel) : Screen
}

/** Notes on the main screen and what they were chosen and sorted by. */
data class NoteList(val items: List<NoteSummary>, val filter: Filter, val query: String, val sortBy: SortBy, val ascending: Boolean) {
    fun sameKind(other: NoteList) = copy(items = emptyList()) == other.copy(items = emptyList())
}

/** Things to tell the user once. */
sealed interface Message {
    data class Trashed(val ids: Collection<Long>) : Message
    data class Imported(val count: Int) : Message
    data object ImportFailed : Message
    data object Exported : Message
    data object ExportFailed : Message
    data object DrawingFailed : Message
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app
    private val repository = app.repository

    /** False only when the app has just started. */
    var started = false

    /** Opened screens, the last one is visible. */
    val screens = mutableStateListOf<Screen>(Screen.Home)

    val filter = MutableStateFlow<Filter>(Filter.All)
    val query = MutableStateFlow("")
    var selected by mutableStateOf(emptySet<Long>())
    val gridState = LazyGridState()

    private val _messages = Channel<Message>(Channel.UNLIMITED)
    val messages = _messages.receiveAsFlow()

    private var shown: NoteList? = null

    /** Null until the first load finishes. A search always covers all folders. */
    val notes: StateFlow<NoteList?> =
        combine(repository.changes, filter, query) { _, f, q -> f to q }
            .mapLatest { (f, q) -> NoteList(repository.read { list(if (q.isBlank()) f else Filter.All, q) }, f, q, SortBy.MODIFIED, false) }
            .combine(app.prefs.state) { list, p -> list.copy(items = list.items.sorted(p.sortBy, p.ascending), sortBy = p.sortBy, ascending = p.ascending) }
            .distinctUntilChanged()
            .onEach { new ->
                // Another folder, search or order starts from the top. Otherwise the grid would follow the note it was at.
                if (shown?.sameKind(new) == false) gridState.requestScrollToItem(0)
                shown = new
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val trash: StateFlow<List<NoteSummary>> =
        repository.changes.mapLatest { repository.read { list(Filter.Trash, "") }.sortedByDescending { it.modified } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<Folder>> =
        repository.changes.mapLatest { repository.read { folders() } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val counts: StateFlow<Counts> =
        repository.changes.mapLatest { repository.read { counts() } }.stateIn(viewModelScope, SharingStarted.Eagerly, Counts())

    init {
        repository.edit { app.drawings.cleanUp(this) }
    }

    fun edit(change: Repository.() -> Unit) { repository.edit(change) }

    fun show(new: Filter) {
        filter.value = new
        query.value = ""
    }

    fun open(screen: Screen) { screens += screen }

    fun back() {
        val top = screens.last()
        if (top is Screen.Editor) top.model.close()
        if (screens.size > 1) screens.removeAt(screens.lastIndex)
    }

    // Notes

    fun openNote(id: Long) {
        viewModelScope.launch {
            val note = repository.read { note(id) } ?: return@launch
            // Two quick taps must not open two editors.
            if (screens.last() !is Screen.Editor) open(Screen.Editor(EditorModel(repository, note, isNew = false)))
        }
    }

    fun newNote() {
        val now = System.currentTimeMillis()
        val folder = (filter.value as? Filter.InFolder)?.id?.takeIf { query.value.isBlank() }
        val note = Note(0, "", Doc(), folder, app.prefs.state.value.noteTheme, false, now, now, null)
        open(Screen.Editor(EditorModel(repository, note, isNew = true)))
    }

    fun moveToTrash(ids: Collection<Long>) {
        edit { moveToTrash(ids) }
        _messages.trySend(Message.Trashed(ids))
    }

    fun trashOpenNote(model: EditorModel) {
        model.moveToTrash { id -> if (id != null) _messages.trySend(Message.Trashed(listOf(id))) }
        back()
    }

    fun deleteFolder(id: Long) {
        if (filter.value == Filter.InFolder(id)) show(Filter.All)
        edit { deleteFolder(id) }
    }

    fun addFolder(name: String, then: (Long) -> Unit = {}) {
        viewModelScope.launch { then(repository.editNow { addFolder(name) }) }
    }

    // Drawings

    fun draw(editor: EditorModel, id: String?) {
        editor.flush()
        editor.hideKeyboard()
        viewModelScope.launch {
            val sketch = withContext(Dispatchers.IO) { id?.let(app.drawings::sketch) } ?: Sketch()
            if (screens.last() is Screen.Editor) open(Screen.Draw(DrawModel(id, sketch), editor))
        }
    }

    fun finishDrawing(screen: Screen.Draw, save: Boolean) {
        val draw = screen.model
        if (!save) return back()
        if (draw.strokes.isEmpty()) return deleteDrawing(screen)
        if (draw.saving) return
        draw.saving = true
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) { runCatching { app.drawings.save(Sketch(draw.strokes)) } }
                .onFailure { Log.e("Notes", "Drawing not saved", it) }.getOrNull()
            draw.saving = false
            if (id == null) {
                _messages.trySend(Message.DrawingFailed)
                return@launch
            }
            screen.editor.changeDrawing(draw.original, id)
            back()
        }
    }

    fun deleteDrawing(screen: Screen.Draw) {
        screen.model.original?.let { screen.editor.changeDrawing(it, null) }
        back()
    }

    // Backup

    fun export(target: Uri) {
        viewModelScope.launch {
            val result = runCatching { app.backup.save(target) }.onFailure { Log.e("Notes", "Backup not saved", it) }
            _messages.trySend(if (result.isSuccess) Message.Exported else Message.ExportFailed)
        }
    }

    fun import(source: Uri) {
        viewModelScope.launch {
            val result = runCatching { app.backup.load(source) }.onFailure { Log.e("Notes", "Backup not loaded", it) }
            _messages.trySend(result.fold({ Message.Imported(it) }, { Message.ImportFailed }))
        }
    }

    // The system may close the app in the background. These bring the user back to the same place.

    fun pause() = screens.forEach { if (it is Screen.Editor) it.model.pause() }

    fun save(state: Bundle) {
        state.putString("filter", when (val f = filter.value) {
            is Filter.InFolder -> f.id.toString()
            Filter.Uncategorized -> "uncategorized"
            else -> "all"
        })
        screens.filterIsInstance<Screen.Editor>().firstOrNull()?.model?.id?.let { state.putLong("note", it) }
    }

    fun restore(state: Bundle) {
        filter.value = when (val f = state.getString("filter")) {
            null, "all" -> Filter.All
            "uncategorized" -> Filter.Uncategorized
            else -> Filter.InFolder(f.toLong())
        }
        state.getLong("note").takeIf { it != 0L }?.let(::openNote)
    }
}
