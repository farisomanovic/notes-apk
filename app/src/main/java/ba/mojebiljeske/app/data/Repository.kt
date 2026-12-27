package ba.mojebiljeske.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ba.mojebiljeske.app.core.Doc
import ba.mojebiljeske.app.core.Folder
import ba.mojebiljeske.app.core.NoteSummary
import ba.mojebiljeske.app.core.fold
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which notes a list shows. */
sealed interface Filter {
    data object All : Filter
    data object Uncategorized : Filter
    data object Trash : Filter
    data class InFolder(val id: Long) : Filter
}

data class Note(
    val id: Long,
    val title: String,
    val doc: Doc,
    val folderId: Long?,
    val theme: String,
    val pinned: Boolean,
    val created: Long,
    val modified: Long,
    val deleted: Long?,
)

data class Counts(val all: Int = 0, val uncategorized: Int = 0, val trash: Int = 0)

private class Db(context: Context) : SQLiteOpenHelper(context, "notes.db", null, 1) {
    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE folders(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, position INTEGER NOT NULL)")
        // plain, title_fold and plain_fold are derived from title and body, for previews and search.
        db.execSQL(
            """CREATE TABLE notes(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL, body TEXT NOT NULL,
                plain TEXT NOT NULL, title_fold TEXT NOT NULL, plain_fold TEXT NOT NULL,
                drawing TEXT,
                folder_id INTEGER REFERENCES folders(id) ON DELETE SET NULL,
                theme TEXT NOT NULL, pinned INTEGER NOT NULL DEFAULT 0,
                created INTEGER NOT NULL, modified INTEGER NOT NULL, deleted INTEGER)"""
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}

/** All access to the notes. Work runs one at a time on a background thread, in the order it was asked for. */
class Repository(context: Context) {
    private val helper = Db(context)
    private val db get() = helper.writableDatabase
    private val worker = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + worker)

    /** Increases after every change, so that open lists know to reload. */
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes

    /** Runs a change that must finish even if the screen that asked for it is closed. */
    fun edit(change: Repository.() -> Unit) = scope.launch {
        change()
        _changes.update { it + 1 }
    }

    suspend fun <T> read(block: Repository.() -> T): T = withContext(worker) { block() }

    /** Like [edit], but waits and returns a result. */
    suspend fun <T> editNow(block: Repository.() -> T): T =
        withContext(worker) { block() }.also { _changes.update { it + 1 } }

    // The functions below block. Call them inside edit, editNow or read.

    fun list(filter: Filter, query: String): List<NoteSummary> {
        val where = when (filter) {
            Filter.All -> "deleted IS NULL"
            Filter.Uncategorized -> "deleted IS NULL AND folder_id IS NULL"
            Filter.Trash -> "deleted IS NOT NULL"
            is Filter.InFolder -> "deleted IS NULL AND folder_id = ${filter.id}"
        }
        val q = fold(query.trim())
        // When the match is far into the text, the preview starts just before it.
        val at = "instr(plain_fold, ?)"
        val sql = if (q.isEmpty()) "SELECT id, title, substr(plain, 1, $PREVIEW), folder_id, theme, pinned, created, modified, drawing, 0 FROM notes WHERE $where"
        else """SELECT id, title, CASE WHEN $at > 60 THEN substr(plain, $at - 20, $PREVIEW) ELSE substr(plain, 1, $PREVIEW) END,
            folder_id, theme, pinned, created, modified, drawing, $at > 60
            FROM notes WHERE $where AND (instr(title_fold, ?) > 0 OR $at > 0)"""
        val args = if (q.isEmpty()) emptyArray() else Array(5) { q }
        return db.rawQuery(sql, args).rows {
            NoteSummary(
                getLong(0), getString(1), (if (getInt(9) == 1) "…" else "") + getString(2), longOrNull(3), getString(4),
                getInt(5) == 1, getLong(6), getLong(7), getString(8),
            )
        }
    }

    fun note(id: Long): Note? {
        // Android cannot read a row over 2 MB at once, so a long body is read in pieces.
        val body = StringBuilder()
        val length = db.rawQuery("SELECT length(body) FROM notes WHERE id = $id", null).rows { getInt(0) }.firstOrNull() ?: return null
        for (from in 1..length step CHUNK) {
            db.rawQuery("SELECT substr(body, $from, $CHUNK) FROM notes WHERE id = $id", null).rows { body.append(getString(0)) }
        }
        return db.rawQuery("SELECT title, folder_id, theme, pinned, created, modified, deleted FROM notes WHERE id = $id", null).rows {
            Note(id, getString(0), Doc.fromJson(body.toString()), longOrNull(1), getString(2), getInt(3) == 1, getLong(4), getLong(5), longOrNull(6))
        }.firstOrNull()
    }

    fun ids(): List<Long> = db.rawQuery("SELECT id FROM notes ORDER BY id", null).rows { getLong(0) }

    fun insert(note: Note): Long = db.insertOrThrow("notes", null, content(note.title, note.doc).apply {
        put("folder_id", note.folderId?.takeIf { id -> folders().any { it.id == id } })
        put("theme", note.theme)
        put("pinned", note.pinned)
        put("created", note.created)
        put("modified", note.modified)
        put("deleted", note.deleted)
    })

    fun setContent(id: Long, title: String, doc: Doc) =
        set(listOf(id), content(title, doc).apply { put("modified", System.currentTimeMillis()) })

    private fun content(title: String, doc: Doc) = ContentValues().apply {
        val plain = doc.plain()
        put("title", title)
        put("body", doc.toJson())
        put("plain", plain)
        put("title_fold", fold(title))
        put("plain_fold", fold(plain))
        put("drawing", doc.drawings.firstOrNull())
    }

    fun setTheme(id: Long, theme: String) = set(listOf(id), ContentValues().apply { put("theme", theme) })
    fun setPinned(ids: Collection<Long>, pinned: Boolean) = set(ids, ContentValues().apply { put("pinned", pinned) })
    fun moveToFolder(ids: Collection<Long>, folderId: Long?) = set(ids, ContentValues().apply { put("folder_id", folderId) })
    fun moveToTrash(ids: Collection<Long>) = set(ids, ContentValues().apply { put("deleted", System.currentTimeMillis()) })
    fun restore(ids: Collection<Long>) = set(ids, ContentValues().apply { putNull("deleted") })

    fun deleteForever(ids: Collection<Long>) = transaction { ids.forEach { db.delete("notes", "id = $it", null) } }
    fun emptyTrash() { db.delete("notes", "deleted IS NOT NULL", null) }

    private fun set(ids: Collection<Long>, values: ContentValues) =
        transaction { ids.forEach { db.update("notes", values, "id = $it", null) } }

    fun counts(): Counts = db.rawQuery(
        """SELECT count(CASE WHEN deleted IS NULL THEN 1 END),
            count(CASE WHEN deleted IS NULL AND folder_id IS NULL THEN 1 END),
            count(deleted) FROM notes""", null
    ).rows { Counts(getInt(0), getInt(1), getInt(2)) }.first()

    fun folders(): List<Folder> = db.rawQuery(
        """SELECT id, name, (SELECT count(*) FROM notes WHERE folder_id = folders.id AND deleted IS NULL)
            FROM folders ORDER BY position, id""", null
    ).rows { Folder(getLong(0), getString(1), getInt(2)) }

    fun addFolder(name: String): Long {
        val last = db.rawQuery("SELECT ifnull(max(position), 0) FROM folders", null).rows { getInt(0) }.first()
        return db.insertOrThrow("folders", null, ContentValues().apply {
            put("name", name)
            put("position", last + 1)
        })
    }

    fun renameFolder(id: Long, name: String) {
        db.update("folders", ContentValues().apply { put("name", name) }, "id = $id", null)
    }

    /** The notes inside are kept and become uncategorized. */
    fun deleteFolder(id: Long) { db.delete("folders", "id = $id", null) }

    fun moveFolder(id: Long, by: Int) = transaction {
        val order = folders().map { it.id }.toMutableList()
        val from = order.indexOf(id)
        val to = from + by
        if (from >= 0 && to in order.indices) {
            order.add(to, order.removeAt(from))
            order.forEachIndexed { i, folder ->
                db.update("folders", ContentValues().apply { put("position", i) }, "id = $folder", null)
            }
        }
    }

    /** Is this drawing part of any note, including the deleted ones? */
    fun usesDrawing(id: String): Boolean =
        db.rawQuery("SELECT 1 FROM notes WHERE instr(body, ?) > 0 LIMIT 1", arrayOf(id)).rows { 1 }.isNotEmpty()

    fun <T> transaction(block: () -> T): T {
        db.beginTransaction()
        try {
            return block().also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
    }

    private companion object {
        const val PREVIEW = 600
        const val CHUNK = 300_000
    }
}

private inline fun <T> Cursor.rows(row: Cursor.() -> T): List<T> = use {
    val rows = ArrayList<T>(count)
    while (moveToNext()) rows += row()
    rows
}

private fun Cursor.longOrNull(column: Int) = if (isNull(column)) null else getLong(column)
