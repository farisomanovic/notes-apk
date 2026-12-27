package ba.mojebiljeske.app

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ba.mojebiljeske.app.core.Block
import ba.mojebiljeske.app.core.BlockType
import ba.mojebiljeske.app.core.BlockType.*
import ba.mojebiljeske.app.core.Doc
import ba.mojebiljeske.app.core.Run
import ba.mojebiljeske.app.core.Sketch
import ba.mojebiljeske.app.core.Style
import ba.mojebiljeske.app.data.Drawings
import ba.mojebiljeske.app.editor.Look
import ba.mojebiljeske.app.editor.NoteEditText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Types into the editor the way a keyboard does. */
@RunWith(AndroidJUnit4::class)
class EditorTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var edit: NoteEditText
    private lateinit var keyboard: InputConnection

    private fun editor(vararg blocks: Block, test: () -> Unit) = instrumentation.runOnMainSync {
        val context = instrumentation.targetContext
        edit = NoteEditText(context, Drawings(context))
        edit.setLook(Look(em = 40f))
        edit.load(Doc(blocks.toList()), Int.MAX_VALUE)
        keyboard = edit.onCreateInputConnection(EditorInfo())!!
        test()
    }

    /** Word by word with the word underlined while typing, like Gboard. */
    private fun type(text: String) {
        var word = ""
        for (c in text) {
            if (c.isLetter()) {
                word += c
                keyboard.setComposingText(word, 1)
            } else {
                keyboard.finishComposingText()
                word = ""
                keyboard.commitText(c.toString(), 1)
            }
        }
        keyboard.finishComposingText()
    }

    private fun backspace() = keyboard.deleteSurroundingText(1, 0)
    private fun caret(at: Int) = edit.setSelection(at)
    private fun check(vararg blocks: Block) = assertEquals(blocks.toList(), edit.toDoc().blocks)
    private fun b(type: BlockType, text: String = "", vararg runs: Run) = Block(type, text, runs.toList())

    @Test fun plainTyping() = editor {
        type("Prvi red\ndrugi")
        check(b(TEXT, "Prvi red"), b(TEXT, "drugi"))
    }

    @Test fun boldForNewText() = editor {
        type("ab ")
        edit.toggleStyle(Style.BOLD)
        type("cd ef")
        edit.toggleStyle(Style.BOLD)
        type("gh")
        check(b(TEXT, "ab cd efgh", Run(3, 8, Style.BOLD)))
    }

    @Test fun boldInTheMiddleOfAWordBeingTyped() = editor {
        keyboard.setComposingText("ab", 1)
        edit.toggleStyle(Style.BOLD)
        keyboard.setComposingText("abc", 1)
        keyboard.setComposingText("abcd", 1)
        keyboard.commitText("abcd", 1)
        check(b(TEXT, "abcd", Run(2, 4, Style.BOLD)))
    }

    @Test fun styleContinuesOnNewLine() = editor {
        edit.toggleStyle(Style.ITALIC)
        type("a\nb")
        check(b(TEXT, "a", Run(0, 1, 2)), b(TEXT, "b", Run(0, 1, 2)))
    }

    @Test fun stylesOnSelection() = editor(b(TEXT, "abcdef")) {
        edit.setSelection(1, 4); edit.toggleStyle(Style.BOLD)
        edit.setSelection(2, 6); edit.toggleStyle(Style.HIGHLIGHT)
        check(b(TEXT, "abcdef", Run(1, 2, 1), Run(2, 4, 17), Run(4, 6, 16)))
        edit.setSelection(0, 6); edit.toggleStyle(Style.HIGHLIGHT) // not everywhere yet, so it is added
        edit.toggleStyle(Style.HIGHLIGHT)
        check(b(TEXT, "abcdef", Run(1, 4, 1)))
    }

    @Test fun checklist() = editor {
        edit.toggleBlock(CHECK)
        type("mlijeko\nhljeb\n")
        check(b(CHECK, "mlijeko"), b(CHECK, "hljeb"), b(CHECK))
        type("\n") // Enter on the empty item leaves the list
        type("kraj")
        check(b(CHECK, "mlijeko"), b(CHECK, "hljeb"), b(TEXT, "kraj"))
    }

    @Test fun backspaceTurnsItemIntoText() = editor(b(BULLET, "a"), b(BULLET, "b")) {
        caret(edit.length() - 1)
        backspace()
        check(b(BULLET, "a"), b(TEXT, "b"))
        backspace()
        check(b(BULLET, "ab"))
    }

    @Test fun enterInsideItem() = editor(Block(CHECK, "abcd", checked = true)) {
        caret(3)
        type("\n")
        check(Block(CHECK, "ab", checked = true), b(CHECK, "cd"))
    }

    @Test fun enterAfterHeaderIsPlain() = editor {
        edit.toggleBlock(H1)
        type("Naslov\ntekst")
        check(b(H1, "Naslov"), b(TEXT, "tekst"))
    }

    @Test fun pastedLinesBecomeItems() = editor {
        edit.toggleBlock(NUMBER)
        keyboard.commitText("a\nb\nc", 1)
        check(b(NUMBER, "a"), b(NUMBER, "b"), b(NUMBER, "c"))
        assertEquals("1. a\n2. b\n3. c", edit.toDoc().plain())
    }

    @Test fun toggleBlocks() = editor(b(TEXT, "a"), b(QUOTE, "b"), b(TEXT, "c")) {
        edit.selectAll()
        edit.toggleBlock(BULLET)
        check(b(BULLET, "a"), b(BULLET, "b"), b(BULLET, "c"))
        edit.toggleBlock(BULLET)
        check(b(TEXT, "a"), b(TEXT, "b"), b(TEXT, "c"))
    }

    @Test fun deleteEverything() = editor(b(H1, "a"), b(CHECK, "b"), b(TEXT, "c")) {
        edit.selectAll()
        keyboard.commitText("", 1)
        type("x")
        check(b(TEXT, "x"))
    }

    @Test fun deleteAcrossParagraphs() = editor(b(CHECK, "abc"), b(QUOTE, "def"), b(NUMBER, "ghi")) {
        edit.setSelection(2, 7) // from after "a" to after "d"
        keyboard.commitText("", 1)
        check(b(CHECK, "aef"), b(NUMBER, "ghi"))
    }

    @Test fun drawings() {
        val drawings = Drawings(instrumentation.targetContext)
        val one = drawings.save(Sketch())
        val two = drawings.save(Sketch())
        editor(b(CHECK, "abc")) {
            edit.insertDrawing(one)
            type("d")
            check(b(CHECK, "abc"), Block(DRAWING, drawing = one), b(TEXT, "d"))
            edit.replaceDrawing(one, two)
            check(b(CHECK, "abc"), Block(DRAWING, drawing = two), b(TEXT, "d"))
            edit.replaceDrawing(two, null)
            check(b(CHECK, "abc"), b(TEXT, "d"))
        }
    }

    @Test fun drawingDeletedWithBackspace() {
        val id = Drawings(instrumentation.targetContext).save(Sketch())
        editor(Block(DRAWING, drawing = id), b(TEXT, "a")) {
            caret(1)
            backspace()
            check(b(TEXT), b(TEXT, "a"))
        }
    }

    @Test fun formattedNoteSurvivesEditing() = editor(
        b(H2, "h"), b(TEXT, "bold", Run(0, 4, 1)), b(TEXT), b(NUMBER, "x"), b(NUMBER, "y", Run(0, 1, 31)),
    ) {
        val before = edit.toDoc()
        edit.load(before, 0)
        assertEquals(before, edit.toDoc())
        type("z")
        assertTrue(edit.toDoc().blocks.drop(1) == before.blocks.drop(1))
    }

    @Test fun cursorSkipsHiddenCharacter() = editor(b(TEXT, "a"), b(BULLET, "b")) {
        caret(2) // before the hidden character
        assertEquals(3, edit.selectionStart)
        caret(2) // moving left from the start of the item
        assertEquals(1, edit.selectionStart)
    }
}
