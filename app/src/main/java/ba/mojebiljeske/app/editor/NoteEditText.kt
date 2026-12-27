package ba.mojebiljeske.app.editor

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.widget.EditText
import ba.mojebiljeske.app.core.Block
import ba.mojebiljeske.app.core.BlockType
import ba.mojebiljeske.app.core.Doc
import ba.mojebiljeske.app.core.Style
import ba.mojebiljeske.app.core.masksAfterEdit
import ba.mojebiljeske.app.core.runsOf
import ba.mojebiljeske.app.data.Drawings
import kotlin.math.abs

/** Formatting at the cursor, for highlighting toolbar buttons. */
data class Format(val mask: Int = 0, val block: BlockType = BlockType.TEXT)

/**
 * Text field that edits a [Doc].
 *
 * How the document is represented in the text:
 * - every paragraph that is not plain text has a [BlockSpan] and starts with the invisible character [MARK].
 *   Android draws nothing for an empty last line, so without [MARK] a new list item would have no bullet.
 *   Deleting [MARK] with backspace is also what turns a list item back into plain text.
 * - character styles are [InlineSpan]s,
 * - a drawing is the character [PICTURE] with a [DrawingSpan].
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class NoteEditText(context: Context, private val drawings: Drawings) : EditText(context) {

    /** Called after every change made by the user. */
    var onEdit: () -> Unit = {}
    var onFormat: (Format) -> Unit = {}
    var onDrawing: (String) -> Unit = {}
    var onUndo: () -> Unit = {}
    var onRedo: () -> Unit = {}
    var readOnly = false
        set(value) {
            field = value
            isFocusable = !value
            isFocusableInTouchMode = !value
            isCursorVisible = !value
        }

    /** Color of lines under the text, like in a notebook. 0 for none. */
    var ruling = 0

    private var look = Look()
    private val ready = true // false while the parent constructor runs, which already calls some functions here
    private var busy = false // true while this class changes the text by itself

    // Styles chosen with the toolbar for text not typed yet, valid while the cursor is at typingAt.
    private var typing: Int? = null
    private var typingAt = -1

    // The edit in progress.
    private var oldText = ""
    private var oldMasks = IntArray(0)
    private var maskBefore = 0
    private var editStart = 0
    private var editEnd = 0

    private var lastCaret = 0

    init {
        background = null
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        isSaveEnabled = false // the note is restored from storage
        addTextChangedListener(Watcher())
    }

    // region Loading and saving

    fun setLook(new: Look) {
        val doc = toDoc()
        look = new
        setTextColor(new.text)
        setHintTextColor(fade(new.text, 0.4f))
        setTextSize(TypedValue.COMPLEX_UNIT_PX, new.em)
        // A fixed addition, because a multiplier would also leave a big gap under drawings.
        setLineSpacing(new.em * 0.3f, 1f)
        load(doc, selectionStart)
    }

    fun load(doc: Doc, caret: Int) {
        val s = SpannableStringBuilder()
        val blocks = doc.blocks.ifEmpty { listOf(Block(BlockType.TEXT)) }
        // The cursor needs a place to go after a drawing at the end.
        val all = if (blocks.last().type == BlockType.DRAWING) blocks + Block(BlockType.TEXT) else blocks
        all.forEachIndexed { i, b ->
            if (i > 0) s.append('\n')
            val start = s.length
            if (b.drawing != null) {
                s.append(PICTURE)
                s.setSpan(DrawingSpan(b.drawing, drawings, pictureWidth()), start, start + 1, FIXED)
            } else {
                if (b.type != BlockType.TEXT) s.append(MARK)
                val from = s.length
                s.append(b.text)
                b.runs.forEach { s.setSpan(InlineSpan(it.mask, look), from + it.start, from + it.end, FIXED) }
                if (b.type != BlockType.TEXT) s.setSpan(BlockSpan(b.type, b.checked, 0, look), start, s.length, FIXED)
            }
        }
        quietly {
            setText(s, BufferType.EDITABLE)
            fixParagraphs()
            setSelection(caret.coerceIn(0, text.length))
        }
        typing = null
        reportFormat()
    }

    fun toDoc() = docOf(text)

    private fun docOf(s: Spanned): Doc {
        val masks = masks(s, 0, s.length)
        val blocks = mutableListOf<Block>()
        fun add(type: BlockType, from: Int, to: Int, checked: Boolean = false) {
            blocks += Block(type, s.substring(from, to), runsOf(masks.copyOfRange(from, to)), checked)
        }
        paragraphs(s) { start, end ->
            val span = blockAt(s, start)
            if (span != null) return@paragraphs add(span.type, start + 1, end, span.checked)
            val pictures = s.getSpans(start, end, DrawingSpan::class.java)
                .filter { s.getSpanEnd(it) > s.getSpanStart(it) }.sortedBy { s.getSpanStart(it) }
            var from = start
            for (picture in pictures) {
                val at = s.getSpanStart(picture)
                if (at > from) add(BlockType.TEXT, from, at)
                blocks += Block(BlockType.DRAWING, drawing = picture.id)
                from = at + 1
            }
            if (pictures.isEmpty() || from < end) add(BlockType.TEXT, from, end)
        }
        return Doc(blocks)
    }

    // endregion
    // region Commands from the toolbar

    fun toggleStyle(style: Int) {
        val (start, end) = selection()
        if (start == end) {
            typing = maskAtCaret() xor style
            typingAt = start
        } else {
            val masks = masks(text, start, end)
            val styleable = (start until end).filter { text[it] !in SPECIAL }.map { it - start }
            val remove = styleable.all { masks[it] and style != 0 }
            styleable.forEach { masks[it] = if (remove) masks[it] and style.inv() else masks[it] or style }
            setMasks(start, masks)
            onEdit()
        }
        reportFormat()
    }

    /** Changes the selected paragraphs to [type], or back to plain text if they already are. */
    fun toggleBlock(type: BlockType) {
        val (start, end) = selection()
        val starts = mutableListOf<Int>()
        paragraphs(text) { s, e ->
            if (s <= end && e >= start && text.getSpans(s, e, DrawingSpan::class.java).isEmpty()) starts += s
        }
        val target = if (starts.all { blockAt(text, it)?.type == type }) BlockType.TEXT else type
        quietly {
            for (at in starts.asReversed()) { // from the end, so that earlier positions stay valid
                val old = blockAt(text, at)
                old?.let { text.removeSpan(it) }
                if (old != null && target == BlockType.TEXT) text.delete(at, at + 1)
                if (old == null && target != BlockType.TEXT) text.insert(at, MARK.toString())
                if (target != BlockType.TEXT) text.setSpan(BlockSpan(target, false, 0, look), at, at + 1, FIXED)
            }
            fixParagraphs()
            keepCaretAfterMark()
        }
        onEdit()
        reportFormat()
    }

    /** Puts the drawing on its own line at the cursor. */
    fun insertDrawing(id: String) {
        quietly {
            val caret = selection().second
            var start = 0
            var end = 0
            paragraphs(text) { s, e -> if (caret in s..e) { start = s; end = e } }
            val empty = start == end
            val at = if (empty) start else end
            val piece = SpannableStringBuilder()
            if (!empty) piece.append('\n')
            piece.append(PICTURE)
            piece.setSpan(DrawingSpan(id, drawings, pictureWidth()), piece.length - 1, piece.length, FIXED)
            if (at == text.length) piece.append('\n')
            text.insert(at, piece)
            fixParagraphs()
            val picture = text.indexOf(PICTURE, at)
            setSelection((picture + 2).coerceAtMost(text.length))
            keepCaretAfterMark()
        }
        onEdit()
        reportFormat()
    }

    /** Swaps a drawing for its edited version, or removes it when [new] is null. */
    fun replaceDrawing(old: String, new: String?) {
        val span = text.getSpans(0, text.length, DrawingSpan::class.java).firstOrNull { it.id == old } ?: return
        val at = text.getSpanStart(span)
        quietly {
            text.removeSpan(span)
            if (new != null) text.setSpan(DrawingSpan(new, drawings, pictureWidth()), at, at + 1, FIXED)
            else text.delete(at, if (text.getOrNull(at + 1) == '\n') at + 2 else at + 1)
            fixParagraphs()
        }
        onEdit()
    }

    // endregion
    // region Reacting to typing

    private inner class Watcher : TextWatcher {
        override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
            if (busy) return
            oldText = s.substring(start, start + count)
            oldMasks = masks(text, start, start + count)
            maskBefore = if (start > 0) masks(text, start - 1, start)[0] else 0
            if (typingAt != start + count) typing = null
        }

        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
            editStart = start
            editEnd = start + count
        }

        override fun afterTextChanged(s: Editable) {
            if (busy) return
            quietly {
                val new = s.substring(editStart, editEnd)
                val masks = masksAfterEdit(oldText, oldMasks, new, maskBefore, typing)
                // A new line continues in the same style.
                if (typing == null && new.endsWith('\n') && masks.isNotEmpty() && masks.last() != 0) typing = masks.last()
                new.forEachIndexed { i, c -> if (c in SPECIAL) masks[i] = 0 }
                setMasks(editStart, masks)
                s.setSpan(EDIT_END, editEnd, editEnd, Spanned.SPAN_POINT_POINT)
                if (new.any { it in SPECIAL } || oldText.any { it in SPECIAL }) {
                    if (!leaveList(new)) fixParagraphs(editStart, editEnd)
                } else {
                    fixParagraphAt(editStart)
                }
                if ('\n' in new) fixLineSpacing()
                typingAt = s.getSpanStart(EDIT_END)
                s.removeSpan(EDIT_END)
            }
            onEdit()
            reportFormat()
        }
    }

    /**
     * Older versions of Android leave out the spacing of the last line and do not add it when another line
     * comes after it. A tiny change of the spacing makes them measure all lines again.
     */
    private fun fixLineSpacing() {
        if (Build.VERSION.SDK_INT >= 31) return
        val spacing = look.em * 0.3f
        setLineSpacing(if (lineSpacingExtra == spacing) spacing + 0.01f else spacing, 1f)
    }

    /** Enter on an empty list item ends the list. */
    private fun leaveList(new: String): Boolean {
        if (!new.endsWith('\n') || new.count { it == '\n' } != 1) return false
        val newline = editEnd - 1
        val start = newline - 1
        if (start < 0 || text[start] != MARK || blockAt(text, start) == null) return false
        if (editEnd < text.length && text[editEnd] != '\n') return false
        text.delete(start, editEnd)
        fixParagraphs()
        return true
    }

    /** Keeps the span of a paragraph as long as the paragraph. Enough while no lines are added or removed. */
    private fun fixParagraphAt(position: Int) {
        val start = if (position == 0) 0 else text.lastIndexOf('\n', position - 1) + 1
        val span = blockAt(text, start) ?: return
        val newline = text.indexOf('\n', start)
        val end = if (newline < 0) text.length else newline + 1
        if (text.getSpanEnd(span) != end) text.setSpan(span, start, end, FIXED)
    }

    /**
     * Repairs everything about paragraphs: new lines in a list become list items, numbers are counted again,
     * and leftovers of deleted or merged paragraphs are removed. Lines started by a new line character
     * in [from, to) are the ones the user just added.
     */
    private fun fixParagraphs(from: Int = 0, to: Int = 0) {
        val s = text
        var addedEnd = to
        var start = 0
        var previous: BlockSpan? = null
        val keep = HashSet<BlockSpan>()
        while (true) {
            var span = blockAt(s, start)
            if (span == null) {
                val before = previous
                if (start - 1 in from until addedEnd && before != null && (before.type.isList || before.type == BlockType.QUOTE)) {
                    if (s.getOrNull(start) != MARK) {
                        s.insert(start, MARK.toString())
                        addedEnd++
                    }
                    span = BlockSpan(before.type, false, 0, look)
                }
            }
            // Remove special characters that lost their meaning.
            var i = if (span != null) start + 1 else start
            while (i < s.length && s[i] != '\n') {
                if (s[i] == MARK || s[i] == PICTURE && s.getSpans(i, i + 1, DrawingSpan::class.java).none { s.getSpanEnd(it) > s.getSpanStart(it) }) {
                    s.delete(i, i + 1)
                    if (i < addedEnd) addedEnd--
                } else i++
            }
            if (span != null) {
                val number = if (span.type != BlockType.NUMBER) 0 else if (previous?.type == BlockType.NUMBER) previous.number + 1 else 1
                if (span.number != number) {
                    s.removeSpan(span)
                    span = BlockSpan(span.type, span.checked, number, look)
                }
                val end = minOf(i + 1, s.length)
                if (s.getSpanStart(span) != start || s.getSpanEnd(span) != end) s.setSpan(span, start, end, FIXED)
                keep += span
            }
            previous = span
            if (i >= s.length) break
            start = i + 1
        }
        s.getSpans(0, s.length, BlockSpan::class.java).forEach { if (it !in keep) s.removeSpan(it) }
    }

    override fun onSelectionChanged(start: Int, end: Int) {
        super.onSelectionChanged(start, end)
        if (!ready || busy) return
        if (start == end) {
            // The place before MARK looks the same as after it, so the cursor skips it.
            if (text.getOrNull(start) == MARK) {
                val back = lastCaret == start + 1 && start > 0
                lastCaret = start
                return setSelection(if (back) start - 1 else start + 1)
            }
            lastCaret = start
        }
        reportFormat()
    }

    private fun keepCaretAfterMark() {
        val (start, end) = selection()
        if (start == end && text.getOrNull(start) == MARK) setSelection(start + 1)
    }

    // endregion
    // region Touch, keyboard and clipboard

    private var pressed: Any? = null
    private var downX = 0f
    private var downY = 0f

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                pressed = targetAt(event.x, event.y)
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = ViewConfiguration.get(context).scaledTouchSlop
                if (pressed != null && (abs(event.x - downX) > slop || abs(event.y - downY) > slop)) {
                    pressed = null
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> pressed = null
            MotionEvent.ACTION_UP -> pressed?.let {
                pressed = null
                when (it) {
                    is BlockSpan -> toggleCheck(it)
                    is DrawingSpan -> onDrawing(it.id)
                }
                return true
            }
        }
        return if (pressed != null) true else super.onTouchEvent(event)
    }

    /** The checkbox or drawing at this place. */
    private fun targetAt(x: Float, y: Float): Any? {
        val layout = layout ?: return null
        val line = y - totalPaddingTop + scrollY
        if (line < 0 || line > layout.height) return null
        val row = layout.getLineForVertical(line.toInt())
        val start = layout.getLineStart(row)
        val block = blockAt(text, start)
        val indent = x - totalPaddingLeft
        if (block?.type == BlockType.CHECK) {
            val margin = block.getLeadingMargin(true)
            val hit = if (layout.getParagraphDirection(row) > 0) indent <= margin else indent >= layout.width - margin
            if (hit) return block
        }
        return text.getSpans(start, layout.getLineEnd(row), DrawingSpan::class.java).firstOrNull {
            text.getSpanStart(it) in start until layout.getLineEnd(row) && indent in 0f..pictureWidth().toFloat()
        }
    }

    private fun toggleCheck(span: BlockSpan) {
        if (readOnly) return
        val start = text.getSpanStart(span)
        val end = text.getSpanEnd(span)
        if (start < 0) return
        text.removeSpan(span)
        text.setSpan(BlockSpan(span.type, !span.checked, span.number, look), start, end, FIXED)
        onEdit()
    }

    override fun onCreateInputConnection(info: EditorInfo): InputConnection? {
        val target = super.onCreateInputConnection(info) ?: return null
        // The keyboard sees a space instead of MARK, otherwise it would not start list items with a capital letter.
        return object : InputConnectionWrapper(target, true) {
            override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence? =
                super.getTextBeforeCursor(n, flags)?.let { TextUtils.replace(it, arrayOf(MARK.toString()), arrayOf(" ")) }

            override fun getCursorCapsMode(modes: Int): Int {
                val at = selectionStart
                return if (at > 0 && text.getOrNull(at - 1) == MARK) modes and (TextUtils.CAP_MODE_SENTENCES or TextUtils.CAP_MODE_WORDS)
                else super.getCursorCapsMode(modes)
            }
        }
    }

    override fun onTextContextMenuItem(id: Int): Boolean {
        when (id) {
            android.R.id.undo -> { onUndo(); return true }
            android.R.id.redo -> { onRedo(); return true }
            // Text from elsewhere takes the look of the note.
            android.R.id.paste -> return super.onTextContextMenuItem(android.R.id.pasteAsPlainText)
            android.R.id.copy, android.R.id.cut -> {
                val (start, end) = selection()
                val part = text.subSequence(start, end) as Spanned
                val done = super.onTextContextMenuItem(id)
                if (part.any { it == MARK || it == PICTURE }) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    runCatching { clipboard.setPrimaryClip(ClipData.newPlainText(null, docOf(part).plain())) }
                }
                return done
            }
        }
        return super.onTextContextMenuItem(id)
    }

    // endregion
    // region Drawing

    private val rulingPaint = Paint()

    override fun onDraw(canvas: Canvas) {
        val layout = layout
        if (ruling != 0 && layout != null) {
            rulingPaint.color = ruling
            rulingPaint.strokeWidth = look.em / 16
            val step = lineHeight.toFloat()
            var y = totalPaddingTop.toFloat()
            fun line() = canvas.drawLine(paddingLeft.toFloat(), y, (width - paddingRight).toFloat(), y, rulingPaint)
            for (i in 0 until layout.lineCount) {
                y = totalPaddingTop + layout.getLineBottom(i).toFloat()
                line()
            }
            while (y + step < height) {
                y += step
                line()
            }
        }
        super.onDraw(canvas)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw) post {
            // Drawings are as wide as the text.
            for (old in text.getSpans(0, text.length, DrawingSpan::class.java)) {
                val at = text.getSpanStart(old)
                text.removeSpan(old)
                text.setSpan(DrawingSpan(old.id, drawings, pictureWidth()), at, at + 1, FIXED)
            }
        }
    }

    private fun pictureWidth(): Int {
        val room = width - paddingLeft - paddingRight
        return if (room > 0) minOf(room, (520 * resources.displayMetrics.density).toInt()) else 1
    }

    // endregion
    // region Helpers

    private inline fun quietly(change: () -> Unit) {
        val outer = busy
        busy = true
        try {
            change()
        } finally {
            busy = outer
        }
    }

    private fun selection(): Pair<Int, Int> {
        val a = selectionStart.coerceAtLeast(0)
        val b = selectionEnd.coerceAtLeast(0)
        return minOf(a, b) to maxOf(a, b)
    }

    private fun maskAtCaret(): Int {
        val (start, end) = selection()
        if (start != end) return masks(text, start, end).filterIndexed { i, _ -> text[start + i] !in SPECIAL }
            .ifEmpty { listOf(0) }.reduce { a, b -> a and b }
        typing?.let { if (typingAt == start) return it }
        return if (start > 0) masks(text, start - 1, start)[0] else 0
    }

    private fun reportFormat() {
        val caret = selection().first
        val start = if (caret == 0) 0 else text.lastIndexOf('\n', caret - 1) + 1
        onFormat(Format(maskAtCaret(), blockAt(text, start)?.type ?: BlockType.TEXT))
    }

    /** The span of the paragraph starting at [start], or null if it is plain text. */
    private fun blockAt(s: Spanned, start: Int): BlockSpan? {
        if (start >= s.length || s[start] != MARK) return null
        return s.getSpans(start, start + 1, BlockSpan::class.java).firstOrNull { s.getSpanStart(it) == start }
    }

    private inline fun paragraphs(s: CharSequence, action: (start: Int, end: Int) -> Unit) {
        var start = 0
        while (true) {
            val newline = s.indexOf('\n', start)
            action(start, if (newline < 0) s.length else newline)
            if (newline < 0) return
            start = newline + 1
        }
    }

    private fun masks(s: Spanned, from: Int, to: Int): IntArray {
        val masks = IntArray(to - from)
        for (span in s.getSpans(from, to, InlineSpan::class.java)) {
            val a = maxOf(s.getSpanStart(span), from)
            val b = minOf(s.getSpanEnd(span), to)
            if (a < b) masks.fill(span.mask, a - from, b - from)
        }
        return masks
    }

    private fun setMasks(from: Int, masks: IntArray) {
        val s: Spannable = text
        val to = from + masks.size
        val spans = s.getSpans(from, to, InlineSpan::class.java)
        if (spans.none { s.getSpanStart(it) == s.getSpanEnd(it) } && masks(s, from, to).contentEquals(masks)) return
        val a = minOf(from, spans.minOfOrNull { s.getSpanStart(it) } ?: from)
        val b = maxOf(to, spans.maxOfOrNull { s.getSpanEnd(it) } ?: to)
        val all = masks(s, a, b)
        masks.copyInto(all, from - a)
        spans.forEach { s.removeSpan(it) }
        runsOf(all).forEach { s.setSpan(InlineSpan(it.mask, look), a + it.start, a + it.end, FIXED) }
    }

    // endregion

    companion object {
        /** Zero width space. */
        const val MARK = '\u200B'
        const val PICTURE = '\uFFFC'
        private const val SPECIAL = "\n\u200B\uFFFC"
        private const val FIXED = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        private val EDIT_END = Any()
    }
}
