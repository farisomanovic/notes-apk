package ba.mojebiljeske.app.core

import org.junit.Assert.*
import org.junit.Test

class SketchTest {
    private val line = Stroke(-65536, 8f, false, listOf(100f, 100f, 300f, 100f))

    @Test fun jsonRoundTrip() {
        val sketch = Sketch(listOf(line, line.copy(marker = true, points = listOf(1.5f, 2f))))
        assertEquals(sketch, Sketch.fromJson(sketch.toJson()))
        assertNull(Sketch.fromJson("nonsense"))
    }

    @Test fun eraserHitsBetweenPoints() {
        assertTrue(line.touches(200f, 110f, 10f))
        assertFalse(line.touches(200f, 130f, 10f))
        assertFalse(line.touches(330f, 100f, 10f))
        assertTrue(line.copy(points = listOf(5f, 5f)).touches(6f, 6f, 2f))
    }

    @Test fun visiblePartStaysOnPage() {
        for (y in listOf(0f, 700f, 1400f)) {
            val (top, bottom) = Sketch(listOf(line.copy(points = listOf(0f, y)))).visiblePart()
            assertTrue("$top $bottom", top >= 0 && bottom <= Sketch.HEIGHT && bottom - top >= 239f && y in top..bottom)
        }
    }
}
