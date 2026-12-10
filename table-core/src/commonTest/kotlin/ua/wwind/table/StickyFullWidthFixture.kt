package ua.wwind.table

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CoroutineScope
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

    /** What the app does on a click of a heading's button, a collapse toggle for example. */
    var onClick: (row: Int) -> Unit = {}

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

    /** How many times [row] is on screen, as a row or as a pinned copy. */
    fun copiesOf(row: Int): Int = entries.values.count { it.row == row && it.coordinates.isAttached }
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
        Box(
            Modifier.size(80.dp, height).clickable {
                probe.clicks += rowIndex to isPinned
                probe.onClick(rowIndex)
            },
        ) { Text(item.label) }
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

/** The columns of [treeColumns] with an editor on the first, for an `EditableTable`. */
internal fun editableTreeColumns(): ImmutableList<ColumnSpec<TreeRow, String, Unit>> =
    editableTableColumns {
        column("label", valueOf = { it.label }) {
            header("Label")
            width(300.dp, 300.dp)
            resizable(false)
            cell { item, _ -> Text(item.label) }
            editCell { item, _, _ -> Text("editing ${item.label}") }
        }
        column("group", valueOf = { it.group }) {
            header("Group")
            width(300.dp, 300.dp)
            resizable(false)
            cell { item, _ -> Text("g ${item.id}") }
        }
    }

/**
 * A 400 dp wide table, 320 dp tall unless told, of 40 dp rows and 600 dp of columns, so it scrolls
 * both ways. With [editable] it is an `EditableTable`.
 */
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
    height: Dp = 320.dp,
    editable: Boolean = false,
    onState: (TableState<String>) -> Unit = {},
) {
    val columns = remember(editable) { if (editable) editableTreeColumns() else treeColumns() }
    val state =
        rememberTableState(
            columns = persistentListOf("label", "group"),
            settings = settings,
            dimensions = TableDefaults.standardDimensions().copy(rowHeight = ROW_HEIGHT),
        )
    remember(state, groupBy) { if (groupBy) state.groupBy("group") }
    onState(state)
    Box(Modifier.size(400.dp, height)) {
        if (editable) {
            EditableTable(
                itemsCount = itemsCount,
                itemAt = itemAt,
                state = state,
                columns = columns,
                tableData = Unit,
                rowKey = { item, index -> item?.id ?: index },
                onRowClick = onRowClick,
                verticalState = verticalState,
                horizontalState = horizontalState,
                border = TableDefaults.NoBorder,
                fullWidthRows = fullWidthRows,
                peekItemAt = peekItemAt,
            )
        } else {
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
}

/** Full-width rows for every [TreeRow] with a level, drawn by [ProbedHeading] and then [extra]. */
internal fun probedRows(
    probe: HeadingProbe,
    sticky: StickyFullWidthRows<TreeRow>?,
    heightOf: (TreeRow) -> Dp = { ROW_HEIGHT },
    extra: @Composable (rowIndex: Int) -> Unit = {},
): FullWidthRows<TreeRow> =
    FullWidthRows(
        isFullWidth = { it.level != null },
        content = { rowIndex, item ->
            Box {
                ProbedHeading(rowIndex, item, probe, heightOf(item))
                Box(Modifier.padding(start = 100.dp)) { extra(rowIndex) }
            }
        },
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

/** A mounted table with its probes; [rowsTop] is the top of the rows area in root pixels. */
internal class MountedSticky(
    val probe: HeadingProbe,
    val verticalState: LazyListState,
    val horizontalState: ScrollState,
    val rowsTop: Int,
    private val rowPitch: Int,
    private val stateOf: () -> TableState<String>,
    private val scopeOf: () -> CoroutineScope,
    /** A focus target before the table, outside it. */
    val outside: FocusRequester,
    private val outsideFocused: () -> Boolean,
) {
    val state: TableState<String> get() = stateOf()
    val scope: CoroutineScope get() = scopeOf()
    val isOutsideFocused: Boolean get() = outsideFocused()

    /** Tops of the pinned copies relative to the rows area, as (row, top). */
    fun pinnedTops(): List<Pair<Int, Int>> = probe.pinnedRows().map { it to probe.pinnedTop(it) - rowsTop }

    /** How far down the rows area the pinned copies reach, their dividers included; 0 with none. */
    fun stackBottom(): Int = probe.pinnedRows().maxOfOrNull { probe.pinnedTop(it) - rowsTop + rowPitch } ?: 0

    /** Top of the lazy item of [row] relative to the rows area, or null when it is not laid out. */
    fun itemTop(row: Int): Int? =
        verticalState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == row }
            ?.offset

    /** Rows whose lazy item lies wholly between [from] and the bottom of the rows area. */
    fun rowsInView(from: Int): List<Int> {
        val info = verticalState.layoutInfo
        return info.visibleItemsInfo
            .filter { it.offset >= from && it.offset + it.size <= info.viewportSize.height }
            .map { it.index }
    }

    val selectedRow: Int? get() = state.selection.selectedCell?.rowIndex
}

/**
 * Mounts a tree and reads where the rows area starts. With [focusBody] the table's body holds the
 * keyboard focus afterwards; [onRead] hears every row the table asks for.
 */
@OptIn(ExperimentalTestApi::class)
@Suppress("LongParameterList")
internal fun ComposeUiTest.mountSticky(
    rows: List<TreeRow>,
    sticky: (HeadingProbe) -> StickyFullWidthRows<TreeRow>?,
    settings: TableSettings = TableSettings(),
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    heightOf: (TreeRow) -> Dp = { ROW_HEIGHT },
    groupBy: Boolean = false,
    onRowClick: ((TreeRow) -> Unit)? = null,
    focusBody: Boolean = false,
    embedded: Boolean = false,
    rowBlocks: RowBlocks<TreeRow>? = null,
    height: Dp = 320.dp,
    verticalState: LazyListState = LazyListState(),
    editable: Boolean = false,
    onRead: (row: Int) -> Unit = {},
    headingExtra: @Composable (rowIndex: Int) -> Unit = {},
): MountedSticky {
    val probe = HeadingProbe()
    val horizontalState = ScrollState(0)
    val before = FocusRequester()
    var beforeFocused = false
    lateinit var state: TableState<String>
    lateinit var scope: CoroutineScope
    setContent {
        scope = rememberCoroutineScope()
        val fullWidthRows = remember { probedRows(probe, sticky(probe), heightOf, headingExtra) }
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            Column {
                Box(
                    Modifier
                        .size(1.dp)
                        .focusRequester(before)
                        .onFocusChanged { beforeFocused = it.isFocused }
                        .focusable(),
                )
                StickyTable(
                    rows = rows,
                    fullWidthRows = fullWidthRows,
                    verticalState = verticalState,
                    horizontalState = horizontalState,
                    settings = settings,
                    // The only way to a row: the table has no `peekItemAt` to go around it.
                    itemAt = { index ->
                        onRead(index)
                        rows.getOrNull(index)
                    },
                    groupBy = groupBy,
                    onRowClick = onRowClick,
                    embedded = embedded,
                    rowBlocks = rowBlocks,
                    height = height,
                    editable = editable,
                    onState = { state = it },
                )
            }
        }
    }
    waitForIdle()
    if (focusBody) {
        runOnIdle { before.requestFocus() }
        waitForIdle()
        // The header, then the body.
        repeat(2) { press(Key.Tab) }
    }
    // The list is the only thing here that scrolls vertically: its node is the rows area. An embedded
    // table has none.
    val rowsTop =
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNodes()
            .firstOrNull()
            ?.boundsInRoot
            ?.top
            ?.roundToInt() ?: 0
    return MountedSticky(
        probe = probe,
        verticalState = verticalState,
        horizontalState = horizontalState,
        rowsTop = rowsTop,
        rowPitch = pitch(),
        stateOf = { state },
        scopeOf = { scope },
        outside = before,
        outsideFocused = { beforeFocused },
    )
}

/**
 * Turns the mouse wheel over [at] and returns how far the body of same-height rows scrolled, in
 * pixels. The clock is stepped by hand: in a browser a wheel scroll never reports idle to the test.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.wheelOver(
    table: MountedSticky,
    at: Offset,
): Int {
    val pitch = pitch()
    val scrolled = { table.verticalState.run { firstVisibleItemIndex * pitch + firstVisibleItemScrollOffset } }
    val before = runOnIdle { scrolled() }
    mainClock.autoAdvance = false
    onRoot().performMouseInput {
        moveTo(at)
        scroll(10f)
    }
    mainClock.advanceTimeBy(WHEEL_SETTLE_MS)
    return scrolled() - before
}

private const val WHEEL_SETTLE_MS = 500L

/** The settings of a phone, where a finger drags the table: also the way to scroll it there. */
internal val dragToScroll = TableSettings(enableDragToScroll = true)

/**
 * Drags a finger up from [at] and returns how far the body of same-height rows scrolled, in pixels.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.dragUpOver(
    table: MountedSticky,
    at: Offset,
): Int {
    val pitch = pitch()
    val scrolled = { table.verticalState.run { firstVisibleItemIndex * pitch + firstVisibleItemScrollOffset } }
    val before = runOnIdle { scrolled() }
    onRoot().performTouchInput { swipe(start = at, end = at.copy(y = at.y - DRAG_PX), durationMillis = DRAG_MS) }
    waitForIdle()
    return runOnIdle { scrolled() } - before
}

private const val DRAG_PX = 120f
private const val DRAG_MS = 200L

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.press(key: Key) {
    onRoot().performKeyInput { pressKey(key) }
    waitForIdle()
}

/** Selects the first cell of [row], as a click on it would. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.select(
    table: MountedSticky,
    row: Int,
) {
    runOnIdle {
        table.state.selection.selectCell(row, "label")
        table.state.selection.focusRow(row)
    }
    waitForIdle()
}
