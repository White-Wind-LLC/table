package ua.wwind.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isNotEmpty
import assertk.assertions.isTrue
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

private data class BadgeRow(
    val id: Int,
)

private const val TITLE = "Region"
private const val BADGE = "no access to this field"

/**
 * A header that shows a badge beside its title: the title gives way to the badge when space runs out. It merges
 * its texts into one node, as a tooltip anchor does.
 */
@androidx.compose.runtime.Composable
private fun BadgedHeader(
    key: String,
    badge: Boolean,
) {
    Row(Modifier.semantics(mergeDescendants = true) {}) {
        Text(
            TITLE,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).testTag("title:$key"),
        )
        if (badge) Text(BADGE, maxLines = 1, softWrap = false)
    }
}

private fun badgeColumns(badge: () -> Boolean) =
    tableColumns<BadgeRow, String, Unit> {
        column("measured", valueOf = { it.id }) {
            header { BadgedHeader("measured", badge()) }
            title { TITLE }
            width(8.dp)
            autoWidth()
            measureHeader()
            cell { _, _ -> Text("x") }
        }
        column("plain", valueOf = { it.id }) {
            header { BadgedHeader("plain", badge()) }
            title { TITLE }
            width(8.dp)
            autoWidth()
            cell { _, _ -> Text("x") }
        }
    }

/**
 * `measureHeader` fits a column to the header it declares, not to its title text: a badge beside the title
 * counts, so the title stays whole, also when the badge appears after the fit. An explicit width is kept.
 */
@OptIn(ExperimentalTestApi::class)
class MeasureHeaderTest {
    private fun runTable(
        badgeAtStart: Boolean,
        initialWidths: ImmutableMap<String, Dp> = persistentMapOf(),
        block: ComposeUiTest.(state: () -> TableState<String>, showBadge: () -> Unit) -> Unit,
    ) = runComposeUiTest {
        lateinit var state: TableState<String>
        var badge by mutableStateOf(badgeAtStart)
        setContent {
            val columns = remember { badgeColumns { badge } }
            state = rememberTableState(columns = persistentListOf("measured", "plain"), initialWidths = initialWidths)
            Box(Modifier.size(1200.dp, 320.dp)) {
                Table(itemsCount = 5, itemAt = { index -> BadgeRow(index) }, state = state, columns = columns)
            }
        }
        block({ state }, { badge = true })
    }

    @Test
    fun `a column that measures its header fits the title and the badge`() =
        runTable(badgeAtStart = true) { state, _ ->
            waitUntil { state().columns.autoWidthAppliedForData }
            waitForIdle()

            assertThat(isShownWhole("measured")).isTrue()
            // Each header's badge is seen once: the copy the table measures is not in the semantics tree.
            assertThat(onAllNodesWithText(BADGE).fetchSemanticsNodes().size).isEqualTo(2)
            // A column fitted to its title text alone has no room for the badge.
            assertThat(state().columns.widths["measured"]!!).isGreaterThan(state().columns.widths["plain"]!!)
        }

    @Test
    fun `a badge that appears after the fit widens the column`() =
        runTable(badgeAtStart = false) { state, showBadge ->
            waitUntil { state().columns.autoWidthAppliedForData }
            waitForIdle()
            val fitted = state().columns.widths["measured"]!!

            showBadge()
            waitUntil { state().columns.widths["measured"]!! > fitted }
            waitForIdle()

            assertThat(isShownWhole("measured")).isTrue()
            assertThat(state().columns.explicitWidths).isEqualTo(emptyMap())
        }

    @Test
    fun `an explicit width stays when the header grows`() =
        runTable(badgeAtStart = false, initialWidths = persistentMapOf("measured" to 60.dp)) { state, showBadge ->
            waitUntil { state().columns.autoWidthAppliedForData && "measured" in state().columns.headerWidths }
            waitForIdle()
            val header = state().columns.headerWidths["measured"]!!

            showBadge()
            waitUntil { state().columns.headerWidths["measured"]!! > header }
            waitForIdle()

            assertThat(state().columns.widths["measured"]).isEqualTo(60.dp)
        }

    /** Whether the title in the header of column [key] is laid out whole: not ellipsized, not squeezed to nothing. */
    private fun ComposeUiTest.isShownWhole(key: String): Boolean {
        val layouts =
            onAllNodesWithTag("title:$key", useUnmergedTree = true).fetchSemanticsNodes().flatMap { node ->
                val results = mutableListOf<TextLayoutResult>()
                node.config
                    .getOrNull(SemanticsActions.GetTextLayoutResult)
                    ?.action
                    ?.invoke(results)
                results
            }
        assertThat(layouts).isNotEmpty()
        return layouts.all { it.size.width > 0 && !it.isLineEllipsized(0) }
    }
}
