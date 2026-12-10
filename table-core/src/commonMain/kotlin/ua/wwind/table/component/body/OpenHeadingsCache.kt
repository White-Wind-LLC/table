package ua.wwind.table.component.body

import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.SnapshotStateObserver

private const val CAPACITY = 128

/**
 * The headings open at the rows asked for lately. A walk for another row stops at the nearest of
 * them, so scrolling through a long section reads the rows above the viewport once, not per frame.
 *
 * Everything is forgotten when another model asks and when snapshot state a walk read changes: rows
 * above the viewport are composed by nobody, so nothing else would tell. Used on the UI thread.
 */
internal class OpenHeadingsCache : RememberObserver {
    private val chains = HashMap<Int, List<HeadingRef>>()
    private var owner: Any? = null
    private var seenVersion = 0

    // Bumped from wherever the snapshot was applied; read by whoever lays out from a chain.
    private val dataVersion = mutableIntStateOf(0)
    private val observer = SnapshotStateObserver { it() }
    private val onDataChanged: (Any) -> Unit = { dataVersion.intValue++ }

    /** Headings open at [row], outermost first, for the rows [owner] describes. */
    fun chainAt(
        row: Int,
        owner: Any,
        levelAt: (row: Int) -> Int,
        startsGroup: (row: Int) -> Boolean,
    ): List<HeadingRef> {
        // Read outside the walk: a layout made from a chain is made again once the data changed.
        val version = dataVersion.intValue
        if (owner !== this.owner || version != seenVersion || chains.size >= CAPACITY) {
            forget()
            this.owner = owner
            seenVersion = version
        }
        return chains[row] ?: resolve(row, levelAt, startsGroup)
    }

    private fun resolve(
        row: Int,
        levelAt: (row: Int) -> Int,
        startsGroup: (row: Int) -> Boolean,
    ): List<HeadingRef> {
        var complete = true
        val level = { index: Int -> levelAt(index).also { if (it == ROW_NOT_LOADED) complete = false } }
        var chain = emptyList<HeadingRef>()
        // A scope of its own per walk: observing a scope again drops what it read before.
        observer.observeReads(Any(), onDataChanged) {
            // A plain row inside a section has the headings of the row above it.
            val below = chains[row + 1]?.takeIf { row >= 0 && level(row + 1) == ROW_PLAIN && !startsGroup(row + 1) }
            chain = below ?: openHeadings(row, level, startsGroup, known = chains::get)
        }
        // A walk that met a row not loaded yet is made again: nothing tells when the row arrives.
        if (complete) chains[row] = chain
        return chain
    }

    private fun forget() {
        chains.clear()
        observer.clear()
    }

    override fun onRemembered() {
        observer.start()
    }

    override fun onForgotten() {
        observer.stop()
        forget()
    }

    override fun onAbandoned() {
        forget()
    }
}
