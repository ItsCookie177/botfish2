package com.fishbot.overlay

/**
 * Undo/redo berbasis snapshot [PillConfig]. Perubahan yang ditandai coalesce
 * dalam jendela [coalesceMs] (800 ms) dianggap satu langkah.
 */
data class PillEditHistory(
    val current: PillConfig,
    val undo: List<PillConfig> = emptyList(),
    val redo: List<PillConfig> = emptyList(),
    val lastChangeAt: Long = 0L,
) {
    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    fun change(next: PillConfig, coalesce: Boolean, now: Long, coalesceMs: Long = 800L): PillEditHistory {
        if (next == current) return this
        val join = coalesce && undo.isNotEmpty() && now - lastChangeAt < coalesceMs
        return copy(
            current = next,
            undo = if (join) undo else undo + current,
            redo = emptyList(),
            lastChangeAt = now,
        )
    }

    fun reset(next: PillConfig, now: Long): PillEditHistory =
        change(next, coalesce = false, now = now)

    fun undo(now: Long): PillEditHistory {
        if (undo.isEmpty()) return this
        val previous = undo.last()
        return copy(
            current = previous,
            undo = undo.dropLast(1),
            redo = redo + current,
            lastChangeAt = 0L,
        )
    }

    fun redo(now: Long): PillEditHistory {
        if (redo.isEmpty()) return this
        val next = redo.last()
        return copy(
            current = next,
            undo = undo + current,
            redo = redo.dropLast(1),
            lastChangeAt = 0L,
        )
    }
}
