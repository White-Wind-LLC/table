package ua.wwind.table

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableSettings
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import kotlin.math.roundToInt

/** A node of a flattened tree: a heading when [level] is set, else a data row. */
internal data class TreeRow(
    val id: Int,
    val label: String,
    val level: Int? = null,
    val group: String = "g",
)

internal val ROW_HEIGHT: Dp = 40.dp

/**
 * A flattened tree from a compact spec: a non-negative number is a heading of that level, `-n` is
 * `n` data rows. Headings are labelled `H<row>`, data rows `r<row>`.
 */
internal fun tree(vararg spec: Int): List<TreeRow> =
    buildList {
        for (entry in spec) {
            if (entry >= 0) {
                add(TreeRow(size, "H$size", level = entry))
            } else {
                repeat(-entry) { add(TreeRow(size, "r$size")) }
            }
        }
    }

/** Where the headings of a table are laid out, recorded from inside their content. */
internal class HeadingProbe {
    private class Entry(
        val row: Int,
        val isPinned: Boolean,
        val coordinates: LayoutCoordinates,
    )

    // One entry per composed heading: the table also composes rows it never places.
    private val entries = mutableMapOf<Any, Entry>()

    /** Clicks on a heading's button: the row and whether the pinned copy took it. */
    val clicks = mutableListOf<Pair<Int, Boolean>>()

    fun record(
        token: Any,
        row: Int,
        isPinned: Boolean,
        coordinates: LayoutCoordinates,
    ) {
        entries[token] = Entry(row, isPinned, coordinates)
    }

    fun forget(token: Any) {
        entries.remove(token)
    }

    private fun find(
        row: Int,
        isPinned: Boolean,
    ): LayoutCoordinates? =
        entries.values
            .firstOrNull { it.row == row && it.isPinned == isPinned && it.coordinates.isAttached }
            ?.coordinates

    private fun pinned(row: Int): LayoutCoordinates =
        checkNotNull(find(row, isPinned = true)) { "row $row is not pinned" }

    /** Rows with a pinned copy on screen, top to bottom. */
    fun pinnedRows(): List<Int> =
        entries.values
            .filter { it.isPinned && it.coordinates.isAttached }
            .map { it.row }
            .distinct()
            .sortedBy { pinnedBounds(it).top }

    /** Bounds of the pinned copy of [row], clipped by what clips it on screen. */
    fun pinnedBounds(row: Int): Rect = pinned(row).boundsInRoot()

    /** Top of the pinned copy of [row] where it is laid out, clipped or not. */
    fun pinnedTop(row: Int): Int = pinned(row).positionInRoot().y.roundToInt()

    fun inlineTop(row: Int): Int =
        checkNotNull(find(row, isPinned = false)) { "row $row is not on screen" }.positionInRoot().y.roundToInt()

    fun hasInline(row: Int): Boolean = find(row, isPinned = false) != null
}

/**
 * Heading content that reports where it is laid out. Lazy items provide a pinnable container; the
 * overlay above the list does not, which tells a pinned copy from the row.
 */
@Composable
internal fun ProbedHeading(
    rowIndex: Int,
    item: TreeRow,
    probe: HeadingProbe,
    height: Dp = ROW_HEIGHT,
) {
    val isPinned = LocalPinnableContainer.current == null
    val token = remember { Any() }
    DisposableEffect(token) { onDispose { probe.forget(token) } }
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .onGloballyPositioned { probe.record(token, rowIndex, isPinned, it) },
    ) {
        // A button at the start; the rest of the heading takes no input of its own.
        Box(Modifier.size(80.dp, height).clickable { probe.clicks += rowIndex to isPinned }) { Text(item.label) }
    }
}

/** What the app's merged header was last asked to draw, and where it is. */
internal class MergedProbe {
    private var headings: List<StickyFullWidthRow<TreeRow>> = emptyList()
    private var coordinates: LayoutCoordinates? = null
    var clicks = 0

    fun record(headings: List<StickyFullWidthRow<TreeRow>>) {
        this.headings = headings
    }

    fun place(coordinates: LayoutCoordinates?) {
        this.coordinates = coordinates
    }

    val isShown: Boolean get() = coordinates?.isAttached == true

    /** The headings the header lists, outermost first; empty while it is not shown. */
    fun listed(): List<StickyFullWidthRow<TreeRow>> = if (isShown) headings else emptyList()

    fun rows(): List<Int> = listed().map { it.rowIndex }

    fun bounds(): Rect = checkNotNull(coordinates) { "the merged header is not shown" }.boundsInRoot()

    fun top(): Int =
        checkNotNull(coordinates) { "the merged header is not shown" }
            .positionInRoot()
            .y
            .roundToInt()
}

/**
 * Merged header content that reports what it lists and where it is: a button with the labels, then
 * a plain stretch. It is [lineHeight] tall per listed heading, so its height follows its content.
 */
@Composable
internal fun ProbedMergedHeader(
    headings: ImmutableList<StickyFullWidthRow<TreeRow>>,
    probe: MergedProbe,
    lineHeight: Dp = ROW_HEIGHT,
) {
    SideEffect { probe.record(headings) }
    DisposableEffect(probe) { onDispose { probe.place(null) } }
    val height = lineHeight * headings.size
    Row(Modifier.fillMaxWidth().height(height).onGloballyPositioned { probe.place(it) }) {
        Box(Modifier.size(80.dp, height).clickable { probe.clicks++ }) {
            Text(headings.joinToString(" > ") { it.item.label })
        }
    }
}

internal fun treeColumns(): ImmutableList<ColumnSpec<TreeRow, String, Unit>> =
    tableColumns {
        column("label", valueOf = { it.label }) {
            header("Label")
            width(300.dp, 300.dp)
            resizable(false)
            cell { item, _ -> Text(item.label) }
        }
        column("group", valueOf = { it.group }) {
            header("Group")
            width(300.dp, 300.dp)
            resizable(false)
            cell { item, _ -> Text("g ${item.id}") }
        }
    }

/** A 400x320 table of 40 dp rows and 600 dp of columns, so it scrolls both ways. */
@Composable
@Suppress("LongParameterList")
internal fun StickyTable(
    rows: List<TreeRow>,
    fullWidthRows: FullWidthRows<TreeRow>,
    verticalState: LazyListState,
    horizontalState: ScrollState = remember { ScrollState(0) },
    settings: TableSettings = TableSettings(),
    itemAt: (Int) -> TreeRow? = { rows.getOrNull(it) },
    itemsCount: Int = rows.size,
    peekItemAt: ((Int) -> TreeRow?)? = null,
    embedded: Boolean = false,
    groupBy: Boolean = false,
    rowBlocks: RowBlocks<TreeRow>? = null,
    onRowClick: ((TreeRow) -> Unit)? = null,
    onState: (TableState<String>) -> Unit = {},
) {
    val columns = remember { treeColumns() }
    val state =
        rememberTableState(
            columns = persistentListOf("label", "group"),
            settings = settings,
            dimensions = TableDefaults.standardDimensions().copy(rowHeight = ROW_HEIGHT),
        )
    remember(state, groupBy) { if (groupBy) state.groupBy("group") }
    onState(state)
    Box(Modifier.size(400.dp, 320.dp)) {
        Table(
            itemsCount = itemsCount,
            itemAt = itemAt,
            state = state,
            columns = columns,
            rowKey = { item, index -> item?.id ?: index },
            rowBlocks = rowBlocks,
            onRowClick = onRowClick,
            verticalState = verticalState,
            horizontalState = horizontalState,
            border = TableDefaults.NoBorder,
            fullWidthRows = fullWidthRows,
            embedded = embedded,
            peekItemAt = peekItemAt,
        )
    }
}

/** Full-width rows for every [TreeRow] with a level, drawn by [ProbedHeading]. */
internal fun probedRows(
    probe: HeadingProbe,
    sticky: StickyFullWidthRows<TreeRow>?,
    heightOf: (TreeRow) -> Dp = { ROW_HEIGHT },
): FullWidthRows<TreeRow> =
    FullWidthRows(
        isFullWidth = { it.level != null },
        content = { rowIndex, item -> ProbedHeading(rowIndex, item, probe, heightOf(item)) },
        sticky = sticky,
    )

/** Height of a row with its divider, in pixels. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.pitch(): Int = with(density) { ROW_HEIGHT.roundToPx() + 1.dp.roundToPx() }

/** Scrolls the body so that [px] of same-height rows are above the top of the rows area. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.scrollBodyTo(
    verticalState: LazyListState,
    px: Int,
) {
    val pitch = pitch()
    runOnIdle { verticalState.requestScrollToItem(px / pitch, px % pitch) }
    waitForIdle()
}
