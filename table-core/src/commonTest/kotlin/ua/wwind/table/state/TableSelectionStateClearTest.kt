package ua.wwind.table.state

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import ua.wwind.table.config.SelectionMode
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableSettings
import kotlin.test.Test

class TableSelectionStateClearTest {
    private fun selectionIn(mode: SelectionMode): TableSelectionState<String> =
        TableState(
            initialColumns = listOf("a"),
            initialSort = null,
            initialOrder = listOf("a"),
            initialWidths = emptyMap(),
            settings = TableSettings(selectionMode = mode),
            dimensions = TableDefaults.standardDimensions(),
        ).selection

    @Test
    fun `clear drops the focused row and the selected cell in single mode`() {
        val selection = selectionIn(SelectionMode.Single)
        selection.toggleRow(1)
        selection.selectCell(1, "a")

        selection.clear()

        assertThat(selection.selectedIndex).isNull()
        assertThat(selection.selectedCell).isNull()
    }

    @Test
    fun `clear drops the focused row and the selected cell in multiple mode`() {
        val selection = selectionIn(SelectionMode.Multiple)
        selection.toggleRow(1)
        selection.selectCell(1, "a")

        selection.clear()

        assertThat(selection.selectedIndex).isNull()
        assertThat(selection.selectedCell).isNull()
    }

    @Test
    fun `clear drops the selected cell with selection off`() {
        val selection = selectionIn(SelectionMode.None)
        selection.selectCell(1, "a")

        selection.clear()

        assertThat(selection.selectedCell).isNull()
    }

    @Test
    fun `clear keeps the checked rows`() {
        val selection = selectionIn(SelectionMode.Multiple)
        selection.toggleRow(1)
        selection.toggleCheck(0)
        selection.toggleCheck(2)

        selection.clear()

        assertThat(selection.checkedIndices.toList()).isEqualTo(listOf(0, 2))
    }
}
