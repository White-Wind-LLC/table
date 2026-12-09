package ua.wwind.table

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isBetween
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isTrue
import assertk.assertions.isZero
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.config.RowHeightMode
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableSettings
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
    itemAt: (Int) -> SampleRow? = { rows[it] },
    columnWidth: Dp = 120.dp,
    tableWidth: Dp = 400.dp,
    rowHeight: Dp = TableDefaults.standardDimensions().rowHeight,
    settings: TableSettings = TableSettings(),
    horizontalState: ScrollState = rememberScrollState(),
    onRowClick: ((SampleRow) -> Unit)? = null,
    rowEmbedded: (@Composable (rowIndex: Int, item: SampleRow) -> Unit)? = null,
    placeholderRow: (@Composable () -> Unit)? = null,
) {
    val columns = remember(columnWidth) { rowColumns(columnWidth) }
    val state =
        rememberTableState(
            columns = persistentListOf("name", "id"),
            settings = settings,
            dimensions = TableDefaults.standardDimensions().copy(rowHeight = rowHeight),
        )
    Box(Modifier.size(tableWidth, 400.dp)) {
        Table(
            itemsCount = rows.size,
            itemAt = itemAt,
            state = state,
            columns = columns,
            placeholderRow = placeholderRow,
            onRowClick = onRowClick,
            horizontalState = horizontalState,
            border = TableDefaults.NoBorder,
            rowEmbedded = rowEmbedded,
            fullWidthRows = fullWidthRows,
        )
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
        setContent {
            val fullWidthRows =
                remember {
                    FullWidthRows<SampleRow>(
                        isFullWidth = { it.heading },
                        content = { _, _ -> Box(Modifier.height(120.dp).fillMaxWidth().testTag("heading")) },
                    )
                }
            FullWidthTable(fullWidthRows = fullWidthRows, rowHeight = 40.dp, settings = settings)
        }
        val heading = onNodeWithTag("heading").getUnclippedBoundsInRoot()
        assertThat((heading.bottom - heading.top).value).isGreaterThanOrEqualTo(120f)
        val nextRow = onNodeWithText("data 2").getUnclippedBoundsInRoot()
        assertThat(nextRow.top.value).isGreaterThanOrEqualTo(heading.bottom.value)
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
}
