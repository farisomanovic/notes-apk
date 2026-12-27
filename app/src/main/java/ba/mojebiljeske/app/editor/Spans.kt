package ba.mojebiljeske.app.editor

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.Spanned
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import android.text.style.MetricAffectingSpan
import android.text.style.ReplacementSpan
import ba.mojebiljeske.app.core.BlockType
import ba.mojebiljeske.app.core.Style
import ba.mojebiljeske.app.data.Drawings

/** Colors and sizes the spans draw with. */
class Look(
    val text: Int = 0,
    val accent: Int = 0,
    val onAccent: Int = 0,
    val highlight: Int = 0,
    /** Text size in pixels. */
    val em: Float = 0f,
)

/** Everything about one paragraph: size of headers and the sign in front of list items and quotes. */
class BlockSpan(val type: BlockType, val checked: Boolean, val number: Int, private val look: Look) :
    MetricAffectingSpan(), LeadingMarginSpan {

    override fun getLeadingMargin(first: Boolean): Int = when {
        type.isList -> look.em * 1.75f
        type == BlockType.QUOTE -> look.em
        else -> 0f
    }.toInt()

    override fun updateMeasureState(paint: TextPaint) {
        paint.textSize *= when (type) {
            BlockType.H1 -> 1.6f
            BlockType.H2 -> 1.35f
            BlockType.H3 -> 1.15f
            else -> return
        }
        paint.addTypefaceStyle(Typeface.BOLD)
    }

    override fun updateDrawState(paint: TextPaint) {
        updateMeasureState(paint)
        if (type == BlockType.CHECK && checked) {
            paint.isStrikeThruText = true
            paint.color = fade(paint.color, 0.5f)
        }
        if (type == BlockType.QUOTE) paint.color = fade(paint.color, 0.75f)
    }

    override fun drawLeadingMargin(
        canvas: Canvas, paint: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int,
        text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout?,
    ) {
        val em = look.em
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.accent }
        if (type == BlockType.QUOTE) {
            val a = x + dir * em * 0.15f
            val b = x + dir * em * 0.35f
            canvas.drawRect(minOf(a, b), top.toFloat(), maxOf(a, b), bottom.toFloat(), p)
            return
        }
        if (!first || (text as? Spanned)?.getSpanStart(this) != start) return
        val middle = baseline - em * 0.36f
        when (type) {
            BlockType.BULLET -> canvas.drawCircle(x + dir * em * 0.85f, middle, em * 0.17f, p)
            BlockType.NUMBER -> {
                p.textSize = em
                p.textAlign = if (dir > 0) Paint.Align.RIGHT else Paint.Align.LEFT
                val label = "$number."
                // Three digits do not fit at full size.
                val width = p.measureText(label)
                if (width > em * 1.45f) p.textSize = em * em * 1.45f / width
                canvas.drawText(label, x + dir * em * 1.45f, baseline.toFloat(), p)
            }
            BlockType.CHECK -> drawCheckbox(canvas, p, x + dir * em * 0.75f, middle, em)
            else -> Unit
        }
    }

    private fun drawCheckbox(canvas: Canvas, p: Paint, cx: Float, cy: Float, em: Float) {
        val half = em * 0.5f
        val box = RectF(cx - half, cy - half, cx + half, cy + half)
        val line = em * 0.11f
        if (checked) {
            canvas.drawRoundRect(box, em * 0.25f, em * 0.25f, p)
            p.color = look.onAccent
            p.strokeWidth = line * 1.2f
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            p.style = Paint.Style.STROKE
            canvas.drawPath(Path().apply {
                moveTo(cx - half * 0.5f, cy + half * 0.05f)
                lineTo(cx - half * 0.1f, cy + half * 0.42f)
                lineTo(cx + half * 0.55f, cy - half * 0.4f)
            }, p)
        } else {
            p.color = fade(look.text, 0.55f)
            p.style = Paint.Style.STROKE
            p.strokeWidth = line
            box.inset(line / 2, line / 2)
            canvas.drawRoundRect(box, em * 0.22f, em * 0.22f, p)
        }
    }
}

/** Character styles. Spans of this class never overlap, each holds all styles of its text. */
class InlineSpan(val mask: Int, private val look: Look) : MetricAffectingSpan() {
    override fun updateMeasureState(paint: TextPaint) {
        var style = 0
        if (mask and Style.BOLD != 0) style = style or Typeface.BOLD
        if (mask and Style.ITALIC != 0) style = style or Typeface.ITALIC
        if (style != 0) paint.addTypefaceStyle(style)
    }

    override fun updateDrawState(paint: TextPaint) {
        updateMeasureState(paint)
        if (mask and Style.UNDERLINE != 0) paint.isUnderlineText = true
        if (mask and Style.STRIKE != 0) paint.isStrikeThruText = true
        if (mask and Style.HIGHLIGHT != 0) paint.bgColor = look.highlight
    }
}

class DrawingSpan(val id: String, private val drawings: Drawings, private val width: Int) : ReplacementSpan() {
    private val height = (width * drawings.shape(id)).toInt()

    override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        fm?.apply {
            ascent = -height
            top = ascent
            descent = 0
            bottom = 0
        }
        return width
    }

    override fun draw(canvas: Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val area = RectF(x, (y - height).toFloat(), x + width, y.toFloat())
        val bitmap = drawings.bitmap(id)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(area, width * 0.03f, width * 0.03f, Path.Direction.CW) })
        if (bitmap != null) canvas.drawBitmap(bitmap, null, area, Paint(Paint.FILTER_BITMAP_FLAG))
        else canvas.drawColor(0x40808080)
        canvas.restore()
    }
}

@SuppressLint("WrongConstant") // a combination of BOLD and ITALIC is a valid style
private fun TextPaint.addTypefaceStyle(style: Int) {
    val wanted = (typeface?.style ?: 0) or style
    typeface = Typeface.create(typeface, wanted)
    val missing = wanted and typeface.style.inv()
    if (missing and Typeface.BOLD != 0) isFakeBoldText = true
    if (missing and Typeface.ITALIC != 0) textSkewX = -0.25f
}

fun fade(color: Int, alpha: Float) = (color and 0xFFFFFF) or (((color ushr 24) * alpha).toInt() shl 24)
