package ua.wwind.table.state

/**
 * Text typed to start editing a cell, held until that cell's editor takes it, so no keystroke is lost.
 *
 * Not snapshot state: key handling writes it and the editor reads it once, inside its `remember`.
 */
internal class TypedEditInput {
    private var rowIndex: Int = -1
    private var column: Any? = null
    private var text: String? = null

    fun set(
        rowIndex: Int,
        column: Any?,
        text: String,
    ) {
        this.rowIndex = rowIndex
        this.column = column
        this.text = text
    }

    /** Adds [more] to the text still waiting for its editor: keys typed before it composed. False when none waits. */
    fun append(more: String): Boolean {
        val current = text ?: return false
        text = current + more
        return true
    }

    /** The text typed into [column] of [rowIndex], once; null for any other cell or after. */
    fun take(
        rowIndex: Int,
        column: Any?,
    ): String? {
        if (rowIndex != this.rowIndex || column != this.column) return null
        return text.also { clear() }
    }

    /** Drops the text: the edit ended or moved, or the editors are in place and none took it. */
    fun clear() {
        rowIndex = -1
        column = null
        text = null
    }
}
