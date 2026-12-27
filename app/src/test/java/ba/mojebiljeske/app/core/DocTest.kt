package ba.mojebiljeske.app.core

import org.junit.Assert.*
import org.junit.Test

class DocTest {
    private val doc = Doc(listOf(
        Block(BlockType.H1, "Kupovina"),
        Block(BlockType.CHECK, "mlijeko", listOf(Run(0, 3, Style.BOLD or Style.HIGHLIGHT)), checked = true),
        Block(BlockType.CHECK, "hljeb"),
        Block(BlockType.DRAWING, drawing = "abc"),
        Block(BlockType.NUMBER, "a"), Block(BlockType.NUMBER, "b"),
        Block(BlockType.TEXT), Block(BlockType.NUMBER, "\"c\" 🙂"),
    ))

    @Test fun jsonRoundTrip() = assertEquals(doc, Doc.fromJson(doc.toJson()))

    @Test fun plainText() = assertEquals(
        "Kupovina\n☑\uFE0E mlijeko\n☐ hljeb\n1. a\n2. b\n\n1. \"c\" 🙂", doc.plain())

    @Test fun damagedJsonIsSurvived() {
        assertEquals(Doc(), Doc.fromJson("nonsense"))
        val d = Doc.fromJson("""{"blocks":[5,{"t":"future","s":"hi","r":[[0,99,1],[2,1,1]]},{"t":"draw"}]}""")
        assertEquals(Doc(listOf(Block(BlockType.TEXT, "hi", listOf(Run(0, 2, 1))))), d)
    }

    @Test fun blank() {
        assertTrue(Doc(listOf(Block(BlockType.CHECK, " "))).isBlank)
        assertFalse(Doc(listOf(Block(BlockType.DRAWING, drawing = "x"))).isBlank)
    }

    @Test fun runs() = assertEquals(listOf(Run(1, 3, 1), Run(3, 4, 2)), runsOf(intArrayOf(0, 1, 1, 2, 0)))

    // The keyboard replaces "ab" with "abc" although only "c" was typed.
    @Test fun typingContinuesStyle() =
        assertArrayEquals(intArrayOf(1, 1, 1), masksAfterEdit("ab", intArrayOf(1, 1), "abc", 0, null))

    @Test fun typingWithChosenStyle() =
        assertArrayEquals(intArrayOf(0, 0, 1), masksAfterEdit("ab", intArrayOf(0, 0), "abc", 0, 1))

    @Test fun autocorrectKeepsStyle() =
        assertArrayEquals(intArrayOf(1, 1, 1), masksAfterEdit("teh", intArrayOf(1, 1, 1), "the", 0, null))

    @Test fun insertInMiddle() =
        assertArrayEquals(intArrayOf(1, 1, 2), masksAfterEdit("ab", intArrayOf(1, 2), "axb", 0, null))

    @Test fun insertAfterStyled() =
        assertArrayEquals(intArrayOf(4), masksAfterEdit("", intArrayOf(), "x", 4, null))
}
