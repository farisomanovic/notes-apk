package ba.mojebiljeske.app.core

import java.text.Collator

/** A note as shown in lists, without its full content. */
data class NoteSummary(
    val id: Long,
    val title: String,
    val preview: String,
    val folderId: Long?,
    val theme: String,
    val pinned: Boolean,
    val created: Long,
    val modified: Long,
    val drawing: String?,
)

data class Folder(val id: Long, val name: String, val count: Int)

enum class SortBy { MODIFIED, CREATED, TITLE }

/** Pinned notes always come first. Notes without a title are sorted by their text. */
fun List<NoteSummary>.sorted(by: SortBy, ascending: Boolean, collator: Collator = Collator.getInstance()): List<NoteSummary> {
    val order: Comparator<NoteSummary> = when (by) {
        SortBy.MODIFIED -> compareBy { it.modified }
        SortBy.CREATED -> compareBy { it.created }
        SortBy.TITLE -> Comparator { a, b ->
            collator.compare(a.title.ifBlank { a.preview.trim() }, b.title.ifBlank { b.preview.trim() })
        }
    }
    val directed = if (ascending) order else order.reversed()
    return sortedWith(compareByDescending<NoteSummary> { it.pinned }.then(directed).thenBy { it.id })
}
