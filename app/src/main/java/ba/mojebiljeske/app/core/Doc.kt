package ba.mojebiljeske.app.core

import org.json.JSONArray
import org.json.JSONObject

/** What a paragraph is. [code] is what gets stored, so it must never change. */
enum class BlockType(val code: String) {
    TEXT("p"), H1("h1"), H2("h2"), H3("h3"),
    BULLET("ul"), NUMBER("ol"), CHECK("check"), QUOTE("quote"), DRAWING("draw");

    val isHeader get() = this == H1 || this == H2 || this == H3
    val isList get() = this == BULLET || this == NUMBER || this == CHECK

    companion object {
        fun of(code: String) = entries.firstOrNull { it.code == code } ?: TEXT
    }
}

/** Character styles, combined into one Int. Stored, so the values must never change. */
object Style {
    const val BOLD = 1
    const val ITALIC = 2
    const val UNDERLINE = 4
    const val STRIKE = 8
    const val HIGHLIGHT = 16
    val all = listOf(BOLD, ITALIC, UNDERLINE, STRIKE, HIGHLIGHT)
}

/** Characters [start, end) of a block have the styles in [mask]. */
data class Run(val start: Int, val end: Int, val mask: Int)

data class Block(
    val type: BlockType,
    val text: String = "",
    val runs: List<Run> = emptyList(),
    val checked: Boolean = false,
    val drawing: String? = null,
)

/** The content of a note: a list of paragraphs. Independent of Android, so it can be unit tested. */
data class Doc(val blocks: List<Block> = emptyList()) {

    val drawings get() = blocks.mapNotNull { it.drawing }
    val isBlank get() = blocks.all { it.type != BlockType.DRAWING && it.text.isBlank() }

    /** Readable text without formatting: used for previews, search and copying. */
    fun plain(): String {
        var number = 0
        return blocks.filter { it.type != BlockType.DRAWING }.joinToString("\n") { b ->
            number = if (b.type == BlockType.NUMBER) number + 1 else 0
            when (b.type) {
                BlockType.BULLET -> "• "
                BlockType.NUMBER -> "$number. "
                BlockType.CHECK -> if (b.checked) "☑\uFE0E " else "☐ "
                else -> ""
            } + b.text
        }
    }

    fun toJson(): String {
        val array = JSONArray()
        for (b in blocks) {
            val o = JSONObject().put("t", b.type.code)
            if (b.text.isNotEmpty()) o.put("s", b.text)
            if (b.checked) o.put("c", true)
            if (b.drawing != null) o.put("d", b.drawing)
            if (b.runs.isNotEmpty()) o.put("r", JSONArray().apply {
                b.runs.forEach { put(JSONArray().put(it.start).put(it.end).put(it.mask)) }
            })
            array.put(o)
        }
        return JSONObject().put("v", 1).put("blocks", array).toString()
    }

    companion object {
        /** Forgiving on purpose: a damaged part of a note must not make the rest unreadable. */
        fun fromJson(json: String): Doc {
            val array = runCatching { JSONObject(json).getJSONArray("blocks") }.getOrNull() ?: return Doc()
            return Doc((0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val type = BlockType.of(o.optString("t"))
                val drawing = o.optString("d").ifEmpty { null }
                if (type == BlockType.DRAWING && drawing == null) return@mapNotNull null
                val text = o.optString("s").replace('\n', ' ')
                val runs = o.optJSONArray("r")
                Block(
                    type = type,
                    text = text,
                    runs = (0 until (runs?.length() ?: 0)).mapNotNull { k ->
                        val r = runs?.optJSONArray(k) ?: return@mapNotNull null
                        Run(r.optInt(0).coerceIn(0, text.length), r.optInt(1).coerceIn(0, text.length), r.optInt(2))
                            .takeIf { it.start < it.end && it.mask != 0 }
                    },
                    checked = o.optBoolean("c"),
                    drawing = if (type == BlockType.DRAWING) drawing else null,
                )
            })
        }

        fun ofText(text: String) = Doc(text.lines().map { Block(BlockType.TEXT, it) })
    }
}

/** Joins equal neighbouring masks into runs. */
fun runsOf(masks: IntArray): List<Run> {
    val runs = mutableListOf<Run>()
    var from = 0
    for (i in 1..masks.size) {
        if (i == masks.size || masks[i] != masks[from]) {
            if (masks[from] != 0) runs += Run(from, i, masks[from])
            from = i
        }
    }
    return runs
}

/**
 * Styles of a piece of text after an edit replaced it.
 * Keyboards rewrite the whole word on every key press, so characters that stayed the same at the
 * beginning and the end keep their styles, and only the really new ones get [typed].
 * With [typed] null, new characters continue the style of the character before them.
 */
fun masksAfterEdit(old: CharSequence, oldMasks: IntArray, new: CharSequence, before: Int, typed: Int?): IntArray {
    var prefix = 0
    while (prefix < old.length && prefix < new.length && old[prefix] == new[prefix]) prefix++
    var suffix = 0
    while (suffix < old.length - prefix && suffix < new.length - prefix &&
        old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
    val fresh = typed ?: when {
        prefix < old.length - suffix -> oldMasks[prefix] // replacing characters: keep how they looked
        prefix > 0 -> oldMasks[prefix - 1]
        else -> before
    }
    return IntArray(new.length) { i ->
        when {
            i < prefix -> oldMasks[i]
            i >= new.length - suffix -> oldMasks[old.length - (new.length - i)]
            else -> fresh
        }
    }
}
