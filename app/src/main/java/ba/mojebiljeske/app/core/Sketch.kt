package ba.mojebiljeske.app.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot

/** One line drawn with a finger. [points] is x0, y0, x1, y1, ... in page units. */
data class Stroke(val color: Int, val width: Float, val marker: Boolean, val points: List<Float>) {

    fun touches(x: Float, y: Float, radius: Float): Boolean {
        val reach = radius + width / 2
        if (points.size == 2) return hypot(points[0] - x, points[1] - y) <= reach
        return (0..points.size - 4 step 2).any { i ->
            distance(x, y, points[i], points[i + 1], points[i + 2], points[i + 3]) <= reach
        }
    }

    private fun distance(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val length = dx * dx + dy * dy
        val t = if (length == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / length).coerceIn(0f, 1f)
        return hypot(ax + t * dx - x, ay + t * dy - y)
    }
}

/** A drawing kept as lines, not pixels, so it can be edited again and stays sharp. */
data class Sketch(val strokes: List<Stroke> = emptyList()) {

    /** Part of the page (top, bottom) that the note shows: only as tall as what was drawn. */
    fun visiblePart(): Pair<Float, Float> {
        if (strokes.isEmpty()) return 0f to MIN_PART
        val top = strokes.minOf { s -> (1 until s.points.size step 2).minOf { s.points[it] } - s.width / 2 } - MARGIN
        val bottom = strokes.maxOf { s -> (1 until s.points.size step 2).maxOf { s.points[it] } + s.width / 2 } + MARGIN
        val missing = (MIN_PART - (bottom - top)).coerceAtLeast(0f) / 2
        val from = (top - missing).coerceIn(0f, HEIGHT - MIN_PART)
        return from to (bottom + missing).coerceIn(from + MIN_PART, HEIGHT)
    }

    fun toJson(): String = JSONObject().put("v", 1).put("strokes", JSONArray().apply {
        strokes.forEach { s ->
            put(JSONObject().put("c", s.color).put("w", s.width.toDouble()).put("m", s.marker)
                .put("p", JSONArray().apply { s.points.forEach { put((it * 10).toInt()) } }))
        }
    }).toString()

    companion object {
        /** Page size in page units. The page looks the same on every screen. */
        const val WIDTH = 1000f
        const val HEIGHT = 1400f
        private const val MARGIN = 40f
        private const val MIN_PART = 240f

        fun fromJson(json: String): Sketch? = runCatching {
            val array = JSONObject(json).getJSONArray("strokes")
            Sketch((0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                val p = o.getJSONArray("p")
                Stroke(o.getInt("c"), o.getDouble("w").toFloat(), o.getBoolean("m"), List(p.length()) { p.getInt(it) / 10f })
            }.filter { it.points.size >= 2 && it.points.size % 2 == 0 })
        }.getOrNull()
    }
}
