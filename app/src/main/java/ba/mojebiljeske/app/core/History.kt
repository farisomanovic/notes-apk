package ba.mojebiljeske.app.core

/** Undo and redo: remembers whole states, at most [limit] of them. */
class History<T>(initial: T, private val limit: Int = 100) {
    private val past = ArrayDeque<T>()
    private val future = ArrayDeque<T>()
    var current = initial
        private set

    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    /** With [merge] the current step is updated instead of adding a new one (continuous typing). */
    fun push(state: T, merge: Boolean = false) {
        if (state == current) return
        if (!merge || past.isEmpty()) {
            past.addLast(current)
            if (past.size > limit) past.removeFirst()
        }
        current = state
        future.clear()
    }

    fun undo(): T {
        if (canUndo) {
            future.addLast(current)
            current = past.removeLast()
        }
        return current
    }

    fun redo(): T {
        if (canRedo) {
            past.addLast(current)
            current = future.removeLast()
        }
        return current
    }
}
