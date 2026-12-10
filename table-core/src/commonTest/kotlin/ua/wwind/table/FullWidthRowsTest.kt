package ua.wwind.table

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isBetween
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import assertk.assertions.isZero
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.config.DefaultTableCustomization
import ua.wwind.table.config.RowHeightMode
import ua.wwind.table.config.SelectionMode
import ua.wwind.table.config.TableColors
import ua.wwind.table.config.TableCustomization
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableRowContext
import ua.wwind.table.config.TableRowStyle
import ua.wwind.table.config.TableSettings
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

private data class SampleRow(
    val id: Int,
    val name: String,
    val heading: Boolean = false,
)

private val rows =
    listOf(
        SampleRow(0, "data 1"),
        SampleRow(1, "Cell A", heading = true),
        SampleRow(2, "data 2"),
    )

private fun rowColumns(columnWidth: Dp = 120.dp): ImmutableList<ColumnSpec<SampleRow, String, Unit>> =
    tableColumns {
        column("name", valueOf = { it.name }) {
            header("Name")
            width(columnWidth, columnWidth)
            resizable(false)
            cell { item, _ -> Text(item.name) }
        }
        column("id", valueOf = { it.id }) {
            header("Id")
            width(columnWidth, columnWidth)
            resizable(false)
            cell { item, _ -> Text("id ${item.id}") }
        }
    }

@Suppress("LongParameterList")
@Composable
private fun FullWidthTable(
    fullWidthRows: FullWidthRows<SampleRow>,
    items: List<SampleRow> = rows,
    itemAt: (Int) -> SampleRow? = { items[it] },
    columnWidth: Dp = 120.dp,
    tableWidth: Dp = 400.dp,
    tableHeight: Dp = 400.dp,
    rowHeight: Dp = TableDefaults.standardDimensions().rowHeight,
    settings: TableSettings = TableSettings(),
    colors: TableColors = TableDefaults.colors(),
    customization: TableCustomization<SampleRow, String> = DefaultTableCustomization(),
    horizontalState: ScrollState = rememberScrollState(),
    verticalState: LazyListState = rememberLazyListState(),
    embedded: Boolean = false,
    onRowClick: ((SampleRow) -> Unit)? = null,
    rowEmbedded: (@Composable (rowIndex: Int, item: SampleRow) -> Unit)? = null,
    placeholderRow: (@Composable () -> Unit)? = null,
    onState: (TableState<String>) -> Unit = {},
) {
    val columns = remember(columnWidth) { rowColumns(columnWidth) }
    val state =
        rememberTableState(
            columns = persistentListOf("name", "id"),
            settings = settings,
            dimensions = TableDefaults.standardDimensions().copy(rowHeight = rowHeight),
        )
    onState(state)
    Box(Modifier.size(tableWidth, tableHeight)) {
        Table(
            itemsCount = items.size,
            itemAt = itemAt,
            state = state,
            columns = columns,
            placeholderRow = placeholderRow,
            onRowClick = onRowClick,
            customization = customization,
            colors = colors,
            verticalState = verticalState,
            horizontalState = horizontalState,
            border = TableDefaults.NoBorder,
            rowEmbedded = rowEmbedded,
            fullWidthRows = fullWidthRows,
            embedded = embedded,
        )
    }
}

/** Full-width rows whose content is the item's name, tagged `heading`, filling the row's width. */
@Composable
private fun rememberHeadingRows(): FullWidthRows<SampleRow> =
    remember {
        FullWidthRows(
            isFullWidth = { it.heading },
            content = { _, item -> Text(item.name, Modifier.fillMaxWidth().testTag("heading")) },
        )
    }

// CollectionItemInfo has no equals, so compare its fields.
private fun hasItemInfo(
    rowIndex: Int,
    columnSpan: Int,
) = SemanticsMatcher("CollectionItemInfo(row $rowIndex, column span $columnSpan)") { node ->
    node.config.getOrNull(SemanticsProperties.CollectionItemInfo).let {
        it != null && it.rowIndex == rowIndex && it.rowSpan == 1 && it.columnIndex == 0 &&
            it.columnSpan == columnSpan
    }
}

private fun hasCellItemInfoInRow(rowIndex: Int) =
    SemanticsMatcher("a cell CollectionItemInfo in row $rowIndex") { node ->
        node.config.getOrNull(SemanticsProperties.CollectionItemInfo).let {
            it != null && it.rowIndex == rowIndex && it.columnSpan == 1
        }
    }

/** Items the app marks as full-width draw its own content across the viewport instead of cells. */
@OptIn(ExperimentalTestApi::class)
class FullWidthRowsTest {
    @Test
    fun fullWidthItemShowsItsContentAndNoCells() =
        runComposeUiTest {
            setContent {
                val fullWidthRows =
                    remember {
                        FullWidthRows<SampleRow>(
                            isFullWidth = { it.heading },
                            content = { _, item -> Text(item.name, Modifier.testTag("heading")) },
                        )
                    }
                FullWidthTable(fullWidthRows)
            }
            onNodeWithTag("heading").assertIsDisplayed()
            assertThat(onAllNodesWithText("Cell A").fetchSemanticsNodes().size).isEqualTo(1)
            assertThat(onAllNodesWithText("id 1").fetchSemanticsNodes().size).isZero()
            onNodeWithText("data 1").assertIsDisplayed()
            onNodeWithText("id 0").assertIsDisplayed()
            onNodeWithText("data 2").assertIsDisplayed()
            onNodeWithText("id 2").assertIsDisplayed()
        }

    @Test
    fun fullWidthRowIsAsWideAsTheViewportAndStaysOnHorizontalScroll() =
        runComposeUiTest {
            lateinit var horizontalState: ScrollState
            setContent {
                horizontalState = rememberScrollState()
                val fullWidthRows =
                    remember {
                        FullWidthRows<SampleRow>(
                            isFullWidth = { it.heading },
                            content = { _, item -> Text(item.name, Modifier.fillMaxWidth().testTag("heading")) },
                        )
                    }
                FullWidthTable(
                    fullWidthRows = fullWidthRows,
                    columnWidth = 300.dp,
                    tableWidth = 300.dp,
                    horizontalState = horizontalState,
                )
            }
            val before = onNodeWithTag("heading").getUnclippedBoundsInRoot()
            assertThat((before.right - before.left).value).isBetween(299f, 301f)

            runOnIdle { horizontalState.dispatchRawDelta(200f) }
            waitForIdle()

            assertThat(horizontalState.value).isEqualTo(200)
            assertThat(onNodeWithTag("heading").getUnclippedBoundsInRoot().left).isEqualTo(before.left)
        }

    @Test
    fun tallContentGrowsTheRowInFixedHeightMode() = runComposeUiTest { assertTallContentGrowsTheRow(TableSettings()) }

    @Test
    fun tallContentGrowsTheRowInDynamicHeightMode() =
        runComposeUiTest {
            assertTallContentGrowsTheRow(TableSettings(rowHeightMode = RowHeightMode.Dynamic))
        }

    private fun ComposeUiTest.assertTallContentGrowsTheRow(settings: TableSettings) {
        lateinit var state: TableState<String>
        setContent {
            val fullWidthRows =
                remember {
                    FullWidthRows<SampleRow>(
                        isFullWidth = { it.heading },
                        content = { _, _ -> Box(Modifier.height(120.dp).fillMaxWidth().testTag("heading")) },
                    )
                }
            FullWidthTable(
                fullWidthRows = fullWidthRows,
                rowHeight = 40.dp,
                settings = settings,
                onState = { state = it },
            )
        }
        val heading = onNodeWithTag("heading").getUnclippedBoundsInRoot()
        assertThat((heading.bottom - heading.top).value).isGreaterThanOrEqualTo(120f)
        val nextRow = onNodeWithText("data 2").getUnclippedBoundsInRoot()
        assertThat(nextRow.top.value).isGreaterThanOrEqualTo(heading.bottom.value)
        // The row reports its height like any row, for paging keys and the viewport prefetch.
        assertThat(runOnIdle { state.rowHeightsPx[1] }).isEqualTo(with(density) { 120.dp.roundToPx() })
    }

    @Test
    fun contentShorterThanTheRowFillsIt() =
        runComposeUiTest {
            setContent {
                val fullWidthRows =
                    remember {
                        FullWidthRows<SampleRow>(
                            isFullWidth = { it.heading },
                            // What a heading that highlights on hover or focus is: its own height is the text's.
                            content = { _, item -> Text(item.name, Modifier.testTag("heading")) },
                        )
                    }
                // Columns wider than the table together: the row is as wide as the viewport.
                FullWidthTable(fullWidthRows = fullWidthRows, columnWidth = 300.dp, rowHeight = 60.dp)
            }
            // No strip of the row is left under the content, or beside it.
            val heading = onNodeWithTag("heading").getUnclippedBoundsInRoot()
            assertThat(heading.bottom - heading.top).isEqualTo(60.dp)
            assertThat(heading.right - heading.left).isEqualTo(400.dp)
            assertThat(onNodeWithText("data 2").getUnclippedBoundsInRoot().top).isEqualTo(heading.bottom + 1.dp)
        }

    @Test
    fun buttonInsideContentGetsTheClickAndTheRowClickDoesNot() =
        runComposeUiTest {
            var clicked = false
            val rowClicks = mutableListOf<SampleRow>()
            setContent {
                val fullWidthRows =
                    remember {
                        FullWidthRows<SampleRow>(
                            isFullWidth = { it.heading },
                            content = { _, _ -> Button(onClick = { clicked = true }) { Text("Expand") } },
                        )
                    }
                FullWidthTable(fullWidthRows = fullWidthRows, onRowClick = { rowClicks += it })
            }
            onNodeWithText("Expand").performClick()
            waitForIdle()

            assertThat(clicked).isTrue()
            assertThat(rowClicks).isEmpty()
        }

    @Test
    fun rowEmbeddedIsNotDrawnForAFullWidthRow() =
        runComposeUiTest {
            setContent {
                val fullWidthRows =
                    remember {
                        FullWidthRows<SampleRow>(
                            isFullWidth = { it.heading },
                            content = { _, item -> Text(item.name) },
                        )
                    }
                FullWidthTable(
                    fullWidthRows = fullWidthRows,
                    rowEmbedded = { index, _ -> Text("embedded $index") },
                )
            }
            onNodeWithText("embedded 0").assertIsDisplayed()
            assertThat(onAllNodesWithText("embedded 1").fetchSemanticsNodes().size).isZero()
        }

    @Test
    fun placeholderItemIsNotAskedWhetherFullWidth() =
        runComposeUiTest {
            val asked = mutableListOf<Int>()
            setContent {
                val fullWidthRows =
                    remember {
                        FullWidthRows<SampleRow>(
                            // Dereferencing the item throws if the table ever passed the placeholder's null.
                            isFullWidth = { item ->
                                asked += item.id
                                item.heading
                            },
                            content = { _, item -> Text(item.name) },
                        )
                    }
                FullWidthTable(
                    fullWidthRows = fullWidthRows,
                    itemAt = { index -> if (index == 1) null else rows[index] },
                    placeholderRow = { Text("loading") },
                )
            }
            onNodeWithText("loading").assertIsDisplayed()
            onNodeWithText("data 2").assertIsDisplayed()
            assertThat(asked.size).isGreaterThan(0)
            assertThat(asked.filter { it == 1 }).isEmpty()
        }

    @Test
    fun theRowIsOneRowNodeSpanningTheColumnsWithItsContentInside() =
        runComposeUiTest {
            setContent { FullWidthTable(rememberHeadingRows()) }

            val rowNode = hasItemInfo(rowIndex = 1, columnSpan = 2)
            assertThat(onAllNodes(rowNode).fetchSemanticsNodes().size).isEqualTo(1)
            assertThat(onAllNodes(hasCellItemInfoInRow(1)).fetchSemanticsNodes().size).isZero()
            onNode(hasTestTag("heading") and hasAnyAncestor(rowNode)).assertIsDisplayed()
            // The rows around it keep their cells' positions.
            assertThat(onAllNodes(hasCellItemInfoInRow(2)).fetchSemanticsNodes().size).isEqualTo(2)
        }

    @Test
    fun aFullWidthRowNeverLooksSelected() =
        runComposeUiTest {
            lateinit var state: TableState<String>
            val selectedSeen = mutableMapOf<Int, Boolean>()
            val customization =
                object : TableCustomization<SampleRow, String> {
                    @Composable
                    override fun resolveRowStyle(ctx: TableRowContext<SampleRow, String>): TableRowStyle {
                        selectedSeen[ctx.index] = ctx.isSelected
                        return TableRowStyle()
                    }
                }
            setContent {
                FullWidthTable(
                    fullWidthRows = rememberHeadingRows(),
                    settings = TableSettings(selectionMode = SelectionMode.Single),
                    colors = TableDefaults.colors(rowSelectedContainerColor = Color.Red),
                    customization = customization,
                    onState = { state = it },
                )
            }

            runOnIdle { state.selection.focusRow(1) }
            waitForIdle()
            assertThat(selectedSeen[1]).isEqualTo(false)
            assertThat(onRoot().captureToImage().toPixelMap().contains(Color.Red)).isFalse()

            // The same selection on a row with cells does show, so the check above can fail.
            runOnIdle { state.selection.focusRow(0) }
            waitForIdle()
            assertThat(selectedSeen[0]).isEqualTo(true)
            assertThat(onRoot().captureToImage().toPixelMap().contains(Color.Red)).isTrue()
        }

    @Test
    fun theViewportPrefetchMeasuresTheRowAtTheViewportWidth() =
        runComposeUiTest {
            // Wraps to a different height at the viewport's 300 dp than at the table's 600 dp.
            val longText = List(60) { "word$it" }.joinToString(" ")
            val items = List(30) { SampleRow(it, if (it == HEADING) longText else "data $it", it == HEADING) }
            lateinit var state: TableState<String>
            lateinit var verticalState: LazyListState
            setContent {
                verticalState = rememberLazyListState()
                FullWidthTable(
                    fullWidthRows = rememberHeadingRows(),
                    items = items,
                    columnWidth = 300.dp,
                    tableWidth = 300.dp,
                    tableHeight = 250.dp,
                    settings = TableSettings(rowHeightMode = RowHeightMode.Dynamic),
                    verticalState = verticalState,
                    onState = { state = it },
                )
            }
            waitForIdle()
            val (heading, prefetched) =
                runOnIdle {
                    verticalState.layoutInfo.visibleItemsInfo.any { it.index == HEADING } to
                        state.rowHeightsPx[HEADING]
                }
            assertThat(heading).isFalse()
            assertThat(prefetched).isNotNull()

            runOnIdle { verticalState.requestScrollToItem(HEADING) }
            waitForIdle()

            val bounds = onNodeWithTag("heading").getUnclippedBoundsInRoot()
            assertThat((bounds.right - bounds.left).value).isBetween(299f, 301f)
            assertThat(runOnIdle { state.rowHeightsPx[HEADING] }).isEqualTo(prefetched)
        }

    @Test
    fun anEmbeddedTableDrawsAFullWidthRow() =
        runComposeUiTest {
            setContent { FullWidthTable(fullWidthRows = rememberHeadingRows(), embedded = true) }
            onNodeWithTag("heading").assertIsDisplayed()
            assertThat(onAllNodesWithText("Cell A").fetchSemanticsNodes().size).isEqualTo(1)
            assertThat(onAllNodesWithText("id 1").fetchSemanticsNodes().size).isZero()
            onNodeWithText("id 2").assertIsDisplayed()
        }

    @Test
    fun inRtlTheRowStaysAtTheViewportOnHorizontalScroll() =
        runComposeUiTest {
            lateinit var horizontalState: ScrollState
            setContent {
                horizontalState = rememberScrollState()
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    FullWidthTable(
                        fullWidthRows = rememberHeadingRows(),
                        columnWidth = 300.dp,
                        tableWidth = 300.dp,
                        horizontalState = horizontalState,
                    )
                }
            }
            val before = onNodeWithTag("heading").getUnclippedBoundsInRoot()
            assertThat(before.left.value).isBetween(-1f, 1f)
            assertThat(before.right.value).isBetween(299f, 301f)

            runOnIdle { horizontalState.dispatchRawDelta(200f) }
            waitForIdle()

            assertThat(horizontalState.value).isEqualTo(200)
            assertThat(onNodeWithTag("heading").getUnclippedBoundsInRoot()).isEqualTo(before)
        }
}

private const val HEADING = 15

private fun PixelMap.contains(color: Color): Boolean =
    (0 until width).any { x -> (0 until height).any { y -> this[x, y] == color } }
