package ba.mojebiljeske.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ba.mojebiljeske.app.R
import ba.mojebiljeske.app.core.History
import ba.mojebiljeske.app.core.Sketch
import ba.mojebiljeske.app.core.Stroke
import ba.mojebiljeske.app.data.drawStroke

enum class Tool { PEN, MARKER, ERASER }

/** State of the canvas. Kept outside the screen, so rotating the phone does not lose the drawing. */
class DrawModel(val original: String?, start: Sketch) {
    private val history = History(start.strokes)
    private val initial = start.strokes

    var strokes by mutableStateOf(start.strokes)
        private set
    /** The line being drawn right now. */
    var current by mutableStateOf<Stroke?>(null)
        private set
    var tool by mutableStateOf(Tool.PEN)
    var color by mutableStateOf(drawingColors.first())
    var penWidth by mutableFloatStateOf(8f)
    var markerWidth by mutableFloatStateOf(40f)
    var saving by mutableStateOf(false)
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    val changed get() = strokes != initial

    fun down(p: Offset) {
        if (tool == Tool.ERASER) return erase(p, from = p)
        val marker = tool == Tool.MARKER
        current = Stroke(color.toArgb(), if (marker) markerWidth else penWidth, marker, listOf(p.x, p.y))
    }

    fun move(p: Offset) {
        if (tool == Tool.ERASER) return erase(p)
        current = current?.let { it.copy(points = it.points + p.x + p.y) }
    }

    fun up() {
        current?.let { strokes = strokes + it }
        current = null
        history.push(strokes)
        refresh()
    }

    fun cancel() {
        current = null
        strokes = history.current
    }

    private var erasedTo = Offset.Zero

    /** Removes whole lines touched on the way from the last place to [p], so fast moves do not skip any. */
    private fun erase(p: Offset, from: Offset = erasedTo) {
        val steps = ((p - from).getDistance() / ERASER).toInt() + 1
        val left = strokes.filterNot { line ->
            (1..steps).any { i -> (from + (p - from) * (i.toFloat() / steps)).let { line.touches(it.x, it.y, ERASER) } }
        }
        if (left.size != strokes.size) strokes = left
        erasedTo = p
    }

    fun undo() { strokes = history.undo(); refresh() }
    fun redo() { strokes = history.redo(); refresh() }

    private fun refresh() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    private companion object {
        const val ERASER = 14f
    }
}

val drawingColors = listOf(
    0xFF1C1C1C, 0xFF757575, 0xFFD32F2F, 0xFFF57C00, 0xFFFBC02D, 0xFF388E3C, 0xFF0097A7, 0xFF1976D2, 0xFF7B1FA2, 0xFFC2185B, 0xFF6D4C41,
).map { Color(it) }

/** [onDone] gets true to save, false to throw the changes away. */
@Composable
fun DrawScreen(model: DrawModel, onDone: (save: Boolean) -> Unit, onDelete: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    val leave = { if (model.changed) asking = true else onDone(false) }
    BackHandler(enabled = !model.saving) { leave() }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(R.drawable.ic_close, R.string.cancel, onClick = leave)
                Spacer(Modifier.weight(1f))
                IconAction(R.drawable.ic_undo, R.string.undo, enabled = model.canUndo, onClick = model::undo)
                IconAction(R.drawable.ic_redo, R.string.redo, enabled = model.canRedo, onClick = model::redo)
                if (model.original != null) IconAction(R.drawable.ic_delete, R.string.delete_drawing, onClick = onDelete)
                TextButton({ onDone(model.changed) }, enabled = !model.saving) { Text(stringResource(R.string.done)) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), Alignment.Center) { Paper(model) }
            Tools(model)
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.save_drawing)) },
        confirmButton = { TextButton({ asking = false; onDone(true) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton({ asking = false; onDone(false) }) { Text(stringResource(R.string.discard)) } },
    )
}

@Composable
private fun Paper(model: DrawModel) = Canvas(
    Modifier.aspectRatio(Sketch.WIDTH / Sketch.HEIGHT)
        .clip(RoundedCornerShape(12.dp)).background(Color.White)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
        .pointerInput(model) {
            awaitEachGesture {
                fun page(p: Offset) = p * (Sketch.WIDTH / size.width)
                val down = awaitFirstDown()
                down.consume()
                model.down(page(down.position))
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (change == null || change.isConsumed) {
                        model.cancel()
                        break
                    }
                    if (!change.pressed) {
                        model.up()
                        break
                    }
                    if (change.positionChange() != Offset.Zero) {
                        change.historical.forEach { model.move(page(it.position)) }
                        model.move(page(change.position))
                        change.consume()
                    }
                }
            }
        }
) {
    val scale = size.width / Sketch.WIDTH
    drawIntoCanvas {
        val canvas = it.nativeCanvas
        canvas.save()
        canvas.scale(scale, scale)
        model.strokes.forEach(canvas::drawStroke)
        model.current?.let(canvas::drawStroke)
        canvas.restore()
    }
}

@Composable
private fun Tools(model: DrawModel) = Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        @Composable
        fun tool(tool: Tool, icon: Int, label: Int) {
            val name = stringResource(label)
            FilledIconToggleButton(model.tool == tool, { model.tool = tool }, Modifier.semantics { contentDescription = name }) { AppIcon(icon) }
        }
        tool(Tool.PEN, R.drawable.ic_edit, R.string.pen)
        tool(Tool.MARKER, R.drawable.ic_brush, R.string.marker)
        tool(Tool.ERASER, R.drawable.ic_backspace, R.string.eraser)
        val label = stringResource(R.string.line_width)
        val modifier = Modifier.weight(1f).padding(start = 12.dp).semantics { contentDescription = label }
        when (model.tool) {
            Tool.PEN -> Slider(model.penWidth, { model.penWidth = it }, modifier, valueRange = 3f..40f)
            Tool.MARKER -> Slider(model.markerWidth, { model.markerWidth = it }, modifier, valueRange = 20f..100f)
            Tool.ERASER -> Spacer(modifier)
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp)) {
        drawingColors.forEachIndexed { i, color ->
            val name = stringResource(R.string.color_number, i + 1)
            val selected = model.color == color
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .selectable(selected, role = Role.RadioButton) {
                        model.color = color
                        if (model.tool == Tool.ERASER) model.tool = Tool.PEN
                    }
                    .semantics { contentDescription = name },
                Alignment.Center,
            ) {
                Box(
                    Modifier.size(if (selected) 34.dp else 26.dp).clip(CircleShape).background(color)
                        .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                )
            }
        }
    }
}
