package ba.mojebiljeske.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.LruCache
import ba.mojebiljeske.app.core.Sketch
import ba.mojebiljeske.app.core.Stroke
import java.io.File
import java.util.UUID

/**
 * Drawings as files in the app's private storage: a picture shown in notes and the lines it was made of.
 * A saved drawing never changes; editing saves a new one. That way undo in a note always works.
 */
class Drawings(context: Context) {
    private val dir = File(context.filesDir, "drawings").apply { mkdirs() }
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun picture(id: String) = File(dir, "$id.png")
    fun lines(id: String) = File(dir, "$id.json")

    fun save(sketch: Sketch): String {
        val id = UUID.randomUUID().toString()
        val (top, bottom) = sketch.visiblePart()
        val scale = PICTURE_WIDTH / Sketch.WIDTH
        val bitmap = Bitmap.createBitmap(PICTURE_WIDTH, ((bottom - top) * scale).toInt(), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            scale(scale, scale)
            translate(0f, -top)
            sketch.strokes.forEach { drawStroke(it) }
        }
        lines(id).writeText(sketch.toJson())
        picture(id).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        cache.put(id, bitmap)
        return id
    }

    fun sketch(id: String): Sketch? = lines(id).takeIf { it.exists() }?.let { Sketch.fromJson(it.readText()) }

    fun bitmap(id: String): Bitmap? =
        cache.get(id) ?: BitmapFactory.decodeFile(picture(id).path)?.also { cache.put(id, it) }

    /** Height divided by width. */
    fun shape(id: String): Float {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(picture(id).path, size)
        return if (size.outWidth > 0) size.outHeight.toFloat() / size.outWidth else 0.5f
    }

    /** Deletes files no note uses. New files are left alone, their note may not be saved yet. */
    fun cleanUp(repository: Repository) {
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        dir.listFiles().orEmpty()
            .filter { it.lastModified() < dayAgo }
            .groupBy { it.nameWithoutExtension }
            .forEach { (id, files) -> if (!repository.usesDrawing(id)) files.forEach { it.delete() } }
    }

    companion object {
        private const val PICTURE_WIDTH = 1080
        private val ID = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
        fun isId(text: String) = ID.matches(text)
    }
}

// One paint per thread: pictures are made in the background while the canvas draws on the screen.
private val strokePaint = object : ThreadLocal<Paint>() {
    override fun initialValue() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
}

/** Draws a line smoothly, by curving through the middle of neighbouring points. */
fun Canvas.drawStroke(stroke: Stroke) {
    val paint = strokePaint.get()!!
    paint.color = stroke.color
    paint.alpha = if (stroke.marker) 90 else 255
    paint.strokeWidth = stroke.width
    val p = stroke.points
    if (p.size == 2) return drawPoint(p[0], p[1], paint)
    val path = Path().apply { moveTo(p[0], p[1]) }
    for (i in 2 until p.size - 2 step 2) {
        path.quadTo(p[i], p[i + 1], (p[i] + p[i + 2]) / 2, (p[i + 1] + p[i + 3]) / 2)
    }
    path.lineTo(p[p.size - 2], p[p.size - 1])
    drawPath(path, paint)
}
