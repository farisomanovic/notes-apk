package ba.mojebiljeske.app.core

import org.junit.Assert.*
import org.junit.Test
import java.text.Collator
import java.util.Locale

class ListTest {
    private fun note(id: Long, title: String, modified: Long = 0, pinned: Boolean = false, preview: String = "") =
        NoteSummary(id, title, preview, null, "", pinned, created = -modified, modified = modified, drawing = null)

    @Test fun foldIgnoresCaseAndAccents() {
        assertEquals("cevapi, dak, saz", fold("Ćevapi, Đak, šaž"))
        val odd = "İ ẞ 🙂 ŉ ﬁ"
        assertEquals(odd.length, fold(odd).length)
    }

    @Test fun sortsBothWaysWithPinnedFirst() {
        val notes = listOf(note(1, "b", 10), note(2, "a", 30), note(3, "c", 20, pinned = true))
        assertEquals(listOf(3L, 2L, 1L), notes.sorted(SortBy.MODIFIED, false).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), notes.sorted(SortBy.MODIFIED, true).map { it.id })
        assertEquals(listOf(3L, 2L, 1L), notes.sorted(SortBy.CREATED, true).map { it.id })
    }

    @Test fun titlesUseLanguageOrder() {
        val c = Collator.getInstance(Locale.forLanguageTag("bs"))
        val notes = listOf(note(1, "zid"), note(2, "čaj"), note(3, "", preview = "auto"), note(4, "Dom"))
        assertEquals(listOf(3L, 2L, 4L, 1L), notes.sorted(SortBy.TITLE, true, c).map { it.id })
    }

    @Test fun history() {
        val h = History("", limit = 3)
        h.push("a"); h.push("ab", merge = true); h.push("ab c")
        assertEquals("ab", h.undo()); assertEquals("", h.undo()); assertEquals("", h.undo())
        assertEquals("ab", h.redo())
        h.push("x"); assertFalse(h.canRedo)
        repeat(9) { h.push("$it") }
        repeat(9) { h.undo() }
        assertEquals("5", h.current)
    }
}
