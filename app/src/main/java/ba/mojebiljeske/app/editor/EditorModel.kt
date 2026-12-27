package ba.mojebiljeske.app.editor

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ba.mojebiljeske.app.core.Doc
import ba.mojebiljeske.app.core.History
import ba.mojebiljeske.app.data.Note
import ba.mojebiljeske.app.data.Repository

/** One opened note. Outlives the view, which is made again when the phone rotates. Saves by itself. */
class EditorModel(private val repository: Repository, private val note: Note, private val isNew: Boolean) {

    private data class State(val doc: Doc, val caret: Int)

    /** Null until a new note is saved for the first time. Changed only inside repository.edit. */
    @Volatile var id: Long? = if (isNew) null else note.id
        private set

    val readOnly = note.deleted != null
    val created = note.created
    var modified by mutableStateOf(note.modified)
        private set
    var theme by mutableStateOf(note.theme)
        private set
    var pinned by mutableStateOf(note.pinned)
        private set
    var folderId by mutableStateOf(note.folderId)
        private set
    var format by mutableStateOf(Format())
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private var title = note.title
    private val history = History(State(note.doc, 0))
    private var view: EditorView? = null
    private var dirty = false
    private var focusBody = isNew // a new note is ready for typing at once
    private var pendingDrawing: Pair<String?, String?>? = null
    private val handler = Handler(Looper.getMainLooper())
    private val flushLater = Runnable { flush() }

    fun attach(view: EditorView) {
        this.view = view
        view.title.setText(title)
        view.body.load(history.current.doc, history.current.caret)
        view.body.readOnly = readOnly
        view.onTitleChanged { edited() }
        view.body.onEdit = { edited() }
        view.body.onFormat = { format = it }
        view.body.onUndo = { undo() }
        view.body.onRedo = { redo() }
        pendingDrawing?.let { (old, new) ->
            applyDrawing(view, old, new)
            if (old == null) focusBody = true // continue writing under the new drawing
        }
        pendingDrawing = null
        if (focusBody) view.post {
            view.body.requestFocus()
            view.showKeyboard()
        }
        focusBody = false
    }

    /** The app is leaving the screen, maybe only because the phone is being rotated. */
    fun pause() {
        focusBody = view?.body?.isFocused == true
        flush()
    }

    fun detach(view: EditorView) {
        if (this.view !== view) return
        flush()
        this.view = null
    }

    /** Saves a moment after typing stops. Each of these moments is also one step of undo. */
    private fun edited() {
        if (readOnly) return
        dirty = true
        canUndo = true
        handler.removeCallbacks(flushLater)
        handler.postDelayed(flushLater, 500)
    }

    fun hideKeyboard() { view?.hideKeyboard() }

    /** Saves now, if there is something to save. */
    fun flush() {
        handler.removeCallbacks(flushLater)
        val view = view ?: return
        if (!dirty) return
        dirty = false
        val newTitle = view.title.text.toString().replace('\n', ' ')
        val doc = view.body.toDoc()
        val changed = newTitle != title || doc != history.current.doc
        title = newTitle
        if (doc != history.current.doc) history.push(State(doc, view.body.selectionStart))
        updateHistoryButtons()
        if (changed) save()
    }

    private fun save() {
        modified = System.currentTimeMillis()
        val now = note.copy(title = title, doc = history.current.doc, folderId = folderId, theme = theme, pinned = pinned, modified = modified)
        val blank = now.title.isBlank() && now.doc.isBlank
        repository.edit {
            val saved = id
            if (saved != null) setContent(saved, now.title, now.doc)
            else if (!blank) id = insert(now)
        }
    }

    fun undo() = travel { undo() }
    fun redo() = travel { redo() }

    private fun travel(step: History<State>.() -> State) {
        flush()
        val before = history.current
        val state = history.step()
        if (state != before) {
            view?.body?.load(state.doc, state.caret)
            save()
        }
        updateHistoryButtons()
    }

    private fun updateHistoryButtons() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    fun format(action: NoteEditText.() -> Unit) {
        view?.body?.apply {
            requestFocus()
            action()
        }
    }

    /** [old] null inserts [new] at the cursor, [new] null removes [old]. */
    fun changeDrawing(old: String?, new: String?) {
        val view = view
        if (view != null) applyDrawing(view, old, new) else pendingDrawing = old to new
    }

    private fun applyDrawing(view: EditorView, old: String?, new: String?) {
        if (old != null) view.body.replaceDrawing(old, new)
        else if (new != null) view.body.insertDrawing(new)
    }

    fun chooseTheme(key: String) {
        theme = key
        repository.edit { id?.let { setTheme(it, key) } }
    }

    fun togglePinned() {
        pinned = !pinned
        val now = pinned
        repository.edit { id?.let { setPinned(listOf(it), now) } }
    }

    fun chooseFolder(folder: Long?) {
        folderId = folder
        repository.edit { id?.let { moveToFolder(listOf(it), folder) } }
    }

    /** Leaving the note. A new note that ended up empty does not stay in the list. */
    fun close() {
        flush()
        val blank = title.isBlank() && history.current.doc.isBlank
        if (isNew && blank) repository.edit { id?.let { deleteForever(listOf(it)) } }
    }

    /** Calls [done] with the id, or with null if there was nothing to delete. */
    fun moveToTrash(done: (Long?) -> Unit) {
        close()
        repository.edit {
            val saved = id?.takeIf { note(it) != null }
            saved?.let { moveToTrash(listOf(it)) }
            handler.post { done(saved) }
        }
    }
}
