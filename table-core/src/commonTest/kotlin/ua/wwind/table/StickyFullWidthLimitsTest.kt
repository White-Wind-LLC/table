package ua.wwind.table

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import ua.wwind.table.config.SelectionMode
import ua.wwind.table.config.TableSettings
import kotlin.test.Test

/** A text field for a heading: "ab" with the caret at the end, and the keys that reached it. */
private class HeadingField {
    var value by mutableStateOf(TextFieldValue("ab", TextRange(2)))
    val keysReceived = mutableListOf<Key>()
    val focus = FocusRequester()
    val content: @Composable (Int) -> Unit = { _ ->
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            modifier =
                Modifier.focusRequester(focus).onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) keysReceived += event.key
                    false
                },
        )
    }
}

/** Where pinning stops, and how it combines with `groupBy` and with focus inside a pinned heading. */
@OptIn(ExperimentalTestApi::class)
class StickyFullWidthLimitsTest {
    private fun scrollTo(
        table: MountedSticky,
        row: Int,
        offset: Int = 0,
    ) = table.verticalState.requestScrollToItem(row, offset)

    @Test
    fun headingsStackUnderTheGroupHeader() =
        runComposeUiTest {
            val table = mountSticky(tree(0, 1, -40), stackedByLevel, groupBy = true)
            runOnIdle { scrollTo(table, 6, 10) }
            waitForIdle()
            // The sticky group header takes the first row of the rows area.
            assertThat(table.pinnedTops()).containsExactly(0 to pitch(), 1 to 2 * pitch())
        }

    @Test
    fun mergedHeaderSitsUnderTheGroupHeader() =
        runComposeUiTest {
            val merged = MergedProbe()
            val table = mountSticky(tree(0, 1, -40), mergedByLevel(merged), groupBy = true)
            runOnIdle { scrollTo(table, 6, 10) }
            waitForIdle()
            assertThat(merged.rows()).containsExactly(0, 1)
            assertThat(merged.top() - table.rowsTop).isEqualTo(pitch())
        }

    /** Group "a": a heading and ten rows. Group "b": five rows, a heading at row 16, then rows. */
    private fun twoGroups(): List<TreeRow> =
        tree(0, -10).map { it.copy(group = "a") } +
            tree(-5, 0, -30).map { it.copy(id = it.id + 11, label = "b${it.id}", group = "b") }

    @Test
    fun groupBoundaryClosesEveryLevel() =
        runComposeUiTest {
            val table = mountSticky(twoGroups(), stackedByLevel, groupBy = true)
            // Row 11 opens group "b" with an inline header; it is 10 px into the pinned heading's slot.
            runOnIdle { scrollTo(table, 9, 10) }
            waitForIdle()
            assertThat(runOnIdle { table.itemTop(11) }).isEqualTo(2 * pitch() - 10)
            assertThat(table.pinnedTops()).containsExactly(0 to pitch() - 10)

            // Inside group "b", before its own heading: the heading of group "a" is not open here.
            runOnIdle { scrollTo(table, 12, 5) }
            waitForIdle()
            assertThat(table.probe.pinnedRows()).isEmpty()

            runOnIdle { scrollTo(table, 20, 5) }
            waitForIdle()
            assertThat(table.pinnedTops()).containsExactly(16 to pitch())
        }

    @Test
    fun embeddedTablePinsNothing() =
        runComposeUiTest {
            val table = mountSticky(tree(0, 1, -40), stackedByLevel, embedded = true)
            // Every heading is drawn once: an embedded table has no viewport to pin a copy to.
            assertThat(runOnIdle { (0..1).map { table.probe.copiesOf(it) } }).containsExactly(1, 1)
        }

    @Test
    fun activeRowBlocksPinNothing() =
        runComposeUiTest {
            val blocks = RowBlocks<TreeRow>(blockOf = { if (it.id in 5..7) "block" else null })
            val table = mountSticky(tree(0, 1, -40), stackedByLevel, rowBlocks = blocks)
            assertThat(runOnIdle { table.probe.hasInline(0) }).isTrue()
            runOnIdle { scrollTo(table, 15, 10) }
            waitForIdle()
            assertThat(table.probe.pinnedRows()).isEmpty()
        }

    @Test
    fun rowReorderLockPinsNothing() =
        runComposeUiTest {
            val settings = TableSettings(rowReorderEnabled = true)
            val table = mountSticky(tree(0, 1, -40), stackedByLevel, settings = settings)
            assertThat(runOnIdle { table.probe.hasInline(0) }).isTrue()
            runOnIdle { scrollTo(table, 15, 10) }
            waitForIdle()
            assertThat(table.probe.pinnedRows()).isEmpty()
        }

    private val editing = TableSettings(selectionMode = SelectionMode.Single, editingEnabled = true)

    /** An `EditableTable` whose first column has an editor, with [field] in every heading. */
    private fun ComposeUiTest.mountEditable(
        field: HeadingField,
        rows: List<TreeRow> = tree(0, -40),
    ): MountedSticky =
        mountSticky(
            rows = rows,
            sticky = stackedByLevel,
            settings = editing,
            focusBody = true,
            editable = true,
            headingExtra = field.content,
        )

    @Test
    fun keysTypedIntoAPinnedCopyStayInIt() =
        desktopOnlyTest {
            val field = HeadingField()
            val table = mountEditable(field)
            select(table, 12)
            runOnIdle { scrollTo(table, 10) }
            waitForIdle()
            assertThat(table.probe.pinnedRows()).containsExactly(0)

            // The heading's row is far above, so the field on screen is the pinned copy's.
            runOnIdle { field.focus.requestFocus() }
            waitForIdle()
            assertThat(table.state.fullWidthRowFocusOwner).isNotNull()

            press(Key.DirectionLeft)
            assertThat(field.value.selection).isEqualTo(TextRange(1))
            press(Key.DirectionDown)
            press(Key.Enter)
            press(Key.F2)

            assertThat(field.keysReceived).containsExactly(Key.DirectionLeft, Key.DirectionDown, Key.Enter, Key.F2)
            assertThat(table.selectedRow).isEqualTo(12)
            assertThat(table.state.editing.rowIndex).isNull()
        }

    @Test
    fun enterOnTheTableStartsTheEditThePinnedCopyKeptAway() =
        desktopOnlyTest {
            val table = mountEditable(HeadingField())
            select(table, 12)
            runOnIdle { scrollTo(table, 10) }
            waitForIdle()
            assertThat(table.probe.pinnedRows()).containsExactly(0)

            press(Key.Enter)
            assertThat(table.state.editing.rowIndex).isEqualTo(12)
        }

    @Test
    fun rowInsertedAboveAFocusedPinnedCopyKeepsTheFocusInIt() =
        desktopOnlyTest {
            val field = HeadingField()
            val rows = mutableStateListOf<TreeRow>().apply { addAll(tree(0, -40)) }
            val table = mountEditable(field, rows)
            select(table, 12)
            runOnIdle { scrollTo(table, 10) }
            waitForIdle()
            runOnIdle { field.focus.requestFocus() }
            waitForIdle()
            assertThat(table.state.fullWidthRowFocusOwner).isNotNull()

            // Live data: a row arrives above the heading, whose index moves on.
            runOnIdle { rows.add(0, TreeRow(id = 1000, label = "new")) }
            waitForIdle()
            assertThat(table.state.fullWidthRowFocusOwner).isNotNull()
            press(Key.DirectionLeft)
            assertThat(field.value.selection).isEqualTo(TextRange(1))
        }

    @Test
    fun controlFocusedInAPinnedCopyIsAnnounced() =
        desktopOnlyTest {
            val field = HeadingField()
            val table = mountEditable(field)
            select(table, 12)
            runOnIdle { scrollTo(table, 10) }
            waitForIdle()
            // The heading's row is far above: its field is on screen only in the pinned copy, which
            // screen readers do not see.
            assertThat(table.probe.pinnedRows()).containsExactly(0)
            assertThat(onAllNodesWithText("ab").fetchSemanticsNodes()).isEmpty()

            runOnIdle { field.focus.requestFocus() }
            waitForIdle()
            onNode(isFocused()).assertTextEquals("ab")

            runOnIdle { table.outside.requestFocus() }
            waitForIdle()
            assertThat(onAllNodesWithText("ab").fetchSemanticsNodes()).isEmpty()
        }

    @Test
    fun focusTakenElsewhereAsAPinnedCopyGoesAwayStaysThere() =
        desktopOnlyTest {
            val field = HeadingField()
            var onNextHeadingPinned: () -> Unit = {}
            // Row 9 is the next level-0 heading: it pushes the first one out.
            val table =
                mountSticky(
                    rows = tree(0, -8, 0, -40),
                    sticky = stackedByLevel,
                    settings = editing,
                    focusBody = true,
                    headingExtra = { rowIndex ->
                        field.content(rowIndex)
                        // Runs while the overlay lays the next heading out, in the pass that lets the first go.
                        val isPinnedCopy = LocalPinnableContainer.current == null
                        if (rowIndex == 9 && isPinnedCopy) SideEffect { onNextHeadingPinned() }
                    },
                )
            select(table, 5)
            runOnIdle { scrollTo(table, 4) }
            waitForIdle()
            runOnIdle { field.focus.requestFocus() }
            waitForIdle()
            assertThat(table.state.fullWidthRowFocusOwner).isNotNull()

            onNextHeadingPinned = { table.outside.requestFocus() }
            runOnIdle { scrollTo(table, 20) }
            waitForIdle()
            assertThat(table.probe.pinnedRows()).containsExactly(9)
            assertThat(table.isOutsideFocused).isTrue()
            assertThat(table.state.isFocused).isFalse()
        }

    @Test
    fun focusedPinnedCopyGoingAwayReturnsKeysToTheTable() =
        desktopOnlyTest {
            val field = HeadingField()
            // Row 9 is the next level-0 heading: it pushes the first one out.
            val table =
                mountSticky(
                    rows = tree(0, -8, 0, -40),
                    sticky = stackedByLevel,
                    settings = editing,
                    focusBody = true,
                    headingExtra = field.content,
                )
            select(table, 5)
            runOnIdle { scrollTo(table, 4) }
            waitForIdle()
            assertThat(table.probe.pinnedRows()).containsExactly(0)
            runOnIdle { field.focus.requestFocus() }
            waitForIdle()
            assertThat(table.state.fullWidthRowFocusOwner).isNotNull()

            runOnIdle { scrollTo(table, 20) }
            waitForIdle()
            assertThat(table.probe.pinnedRows()).containsExactly(9)
            assertThat(table.state.fullWidthRowFocusOwner).isNull()

            select(table, 22)
            press(Key.DirectionDown)
            assertThat(table.selectedRow).isEqualTo(23)
        }

    @Test
    fun focusedMergedHeaderGoingAwayReturnsKeysToTheTable() =
        desktopOnlyTest {
            val focus = FocusRequester()
            val merged = MergedProbe()
            val sticky: (HeadingProbe) -> StickyFullWidthRows<TreeRow> = {
                StickyFullWidthRows.Merged({ it.level }) { headings ->
                    ProbedMergedHeader(headings, merged)
                    BasicTextField("x", onValueChange = {}, modifier = Modifier.focusRequester(focus))
                }
            }
            val table = mountSticky(tree(0, -40), sticky, settings = editing, focusBody = true)
            select(table, 12)
            runOnIdle { scrollTo(table, 10) }
            waitForIdle()
            runOnIdle { focus.requestFocus() }
            waitForIdle()
            assertThat(table.state.fullWidthRowFocusOwner).isNotNull()

            // Back at the top the heading is in view and the header goes away.
            runOnIdle { scrollTo(table, 0) }
            waitForIdle()
            assertThat(merged.isShown).isEqualTo(false)
            assertThat(table.state.fullWidthRowFocusOwner).isNull()

            select(table, 3)
            press(Key.DirectionDown)
            assertThat(table.selectedRow).isEqualTo(4)
        }
}
