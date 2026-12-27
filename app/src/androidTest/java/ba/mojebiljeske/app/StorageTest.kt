package ba.mojebiljeske.app

import android.content.ContextWrapper
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ba.mojebiljeske.app.core.Block
import ba.mojebiljeske.app.core.BlockType
import ba.mojebiljeske.app.core.Doc
import ba.mojebiljeske.app.core.Sketch
import ba.mojebiljeske.app.core.Stroke
import ba.mojebiljeske.app.data.Backup
import ba.mojebiljeske.app.data.Counts
import ba.mojebiljeske.app.data.Drawings
import ba.mojebiljeske.app.data.Filter
import ba.mojebiljeske.app.data.Note
import ba.mojebiljeske.app.data.Repository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class StorageTest {
    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(target.cacheDir, "test")

    /** A separate place for test data, as if it were another phone. */
    private inner class Phone(name: String) : ContextWrapper(target) {
        val dir = File(root, name).apply { mkdirs() }
        override fun getFilesDir() = dir
        override fun getDatabasePath(name: String) = File(dir, name)
        override fun openOrCreateDatabase(name: String, mode: Int, factory: android.database.sqlite.SQLiteDatabase.CursorFactory?, errorHandler: android.database.DatabaseErrorHandler?) =
            android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name).path, factory, errorHandler)

        val repository = Repository(this)
        val drawings = Drawings(this)
        val backup = Backup(this, repository, drawings)
    }

    @Before fun clean() { root.deleteRecursively() }

    private fun note(title: String, text: String = "", folder: Long? = null, deleted: Long? = null) =
        Note(0, title, Doc.ofText(text), folder, "", false, title.hashCode().toLong(), 2, deleted)

    @Test fun searchCoversTitleAndText() = runBlocking {
        Phone("a").repository.read {
            insert(note("Ćevapi", "luk"))
            insert(note("x", "a".repeat(5000) + " Đačka knjiga"))
            insert(note("obrisano", "luk", deleted = 5))
            assertEquals(listOf("Ćevapi"), list(Filter.All, "cevap").map { it.title })
            assertEquals(listOf("Ćevapi"), list(Filter.All, "LUK").map { it.title })
            val far = list(Filter.All, "dacka").single()
            assertTrue(far.preview, far.preview.startsWith("…") && "Đačka knjiga" in far.preview)
            assertEquals(0, list(Filter.All, "100%").size)
            assertEquals(listOf("obrisano"), list(Filter.Trash, "").map { it.title })
        }
    }

    @Test fun folders() = runBlocking {
        Phone("a").repository.read {
            val (a, b, c) = listOf("a", "b", "c").map { addFolder(it) }
            moveFolder(c, -1); moveFolder(a, -1)
            assertEquals(listOf(a, c, b), folders().map { it.id })
            val n = insert(note("n", folder = c))
            assertEquals(Counts(1, 0, 0), counts())
            deleteFolder(c)
            assertNull(note(n)!!.folderId)
            assertEquals(Counts(1, 1, 0), counts())
            moveToTrash(listOf(n)); assertEquals(Counts(0, 0, 1), counts())
            restore(listOf(n)); assertEquals(Counts(1, 1, 0), counts())
        }
    }

    @Test fun veryLongNote() = runBlocking {
        Phone("a").repository.read {
            val n = note("dugo", ("šest 🙂 ".repeat(30) + "\n").repeat(13_000))
            assertEquals(n.doc, note(insert(n))!!.doc)
            assertEquals(1, list(Filter.All, "").size)
        }
    }

    @Test fun backupMovesEverythingToAnotherPhone() = runBlocking {
        val old = Phone("old")
        val new = Phone("new")
        val file = Uri.fromFile(File(root, "backup.zip"))
        val drawing = old.drawings.save(Sketch(listOf(Stroke(1, 5f, false, listOf(1f, 2f)))))
        old.repository.read {
            val folder = addFolder("Posao")
            insert(note("a", "tekst", folder).copy(theme = "mint", pinned = true))
            insert(note("b").copy(doc = Doc(listOf(Block(BlockType.DRAWING, drawing = drawing)))))
            insert(note("c", deleted = 7))
        }
        old.backup.save(file)
        new.repository.read { addFolder("posao") }
        assertEquals(3, new.backup.load(file))
        assertEquals(0, new.backup.load(file)) // loading twice does not duplicate
        new.repository.read {
            assertEquals(1, folders().size)
            val a = list(Filter.InFolder(folders()[0].id), "").single()
            assertEquals("mint", a.theme)
            assertTrue(a.pinned)
            assertEquals(Counts(2, 1, 1), counts())
        }
        assertEquals(old.drawings.sketch(drawing), new.drawings.sketch(drawing))
        assertNotNull(new.drawings.bitmap(drawing))
    }

    @Test fun wrongFileChangesNothing() = runBlocking {
        val phone = Phone("a")
        val file = File(root, "x.zip").apply { writeText("not a zip") }
        assertTrue(runCatching { phone.backup.load(Uri.fromFile(file)) }.isFailure)
        assertEquals(Counts(), phone.repository.read { counts() })
    }

    @Test fun cleanUpKeepsUsedDrawings() = runBlocking {
        val phone = Phone("a")
        val (used, unused, fresh) = List(3) { phone.drawings.save(Sketch()) }
        listOf(used, unused).flatMap { listOf(phone.drawings.picture(it), phone.drawings.lines(it)) }.forEach { it.setLastModified(1000) }
        phone.repository.read {
            insert(note("a").copy(doc = Doc(listOf(Block(BlockType.DRAWING, drawing = used))), deleted = 1))
            phone.drawings.cleanUp(this)
        }
        assertEquals(listOf(true, false, true), listOf(used, unused, fresh).map { phone.drawings.picture(it).exists() })
    }
}
