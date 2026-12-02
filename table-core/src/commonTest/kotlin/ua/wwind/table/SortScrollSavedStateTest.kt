package ua.wwind.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotMutableState
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.data.SortOrder
import ua.wwind.table.state.SortState
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

/**
 * The table's saved state must fit an Android `Bundle`: a screen's state is saved when it goes under another one in the
 * back stack, and a value the registry cannot hold crashes the app at that moment.
 */
@OptIn(ExperimentalTestApi::class)
class SortScrollSavedStateTest {
    private val columns =
        tableColumns<Int, String, Unit> {
            column("a", valueOf = { it }) {
                header("A")
                width(100.dp, 100.dp)
                cell { item, _ -> Text("row $item") }
            }
        }

    @Test
    fun `a sorted table saves its state into a registry that holds only bundle values`() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null, canBeSaved = ::fitsBundle)

            setContent {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    SortedTable(SortState("a", SortOrder.ASCENDING), rememberLazyListState())
                }
            }
            waitForIdle()

            registry.performSave()
        }

    @Test
    fun `a table restored with the same sort keeps its scroll position`() =
        runComposeUiTest {
            val sort = SortState("a", SortOrder.ASCENDING)
            var registry by mutableStateOf(SaveableStateRegistry(restoredValues = null, canBeSaved = ::fitsBundle))
            var shown by mutableStateOf(true)
            lateinit var list: LazyListState

            setContent {
                if (shown) {
                    CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                        list = rememberLazyListState(initialFirstVisibleItemIndex = SCROLLED_TO)
                        SortedTable(sort, list)
                    }
                }
            }
            waitForIdle()
            val saved = registry.performSave()
            shown = false
            waitForIdle()
            registry = SaveableStateRegistry(restoredValues = saved, canBeSaved = ::fitsBundle)
            shown = true
            waitForIdle()

            assertThat(list.firstVisibleItemIndex).isEqualTo(SCROLLED_TO)
        }

    @Test
    fun `a table restored with another sort scrolls to the top`() =
        runComposeUiTest {
            var sort by mutableStateOf(SortState("a", SortOrder.ASCENDING))
            var registry by mutableStateOf(SaveableStateRegistry(restoredValues = null, canBeSaved = ::fitsBundle))
            var shown by mutableStateOf(true)
            lateinit var list: LazyListState

            setContent {
                if (shown) {
                    CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                        list = rememberLazyListState(initialFirstVisibleItemIndex = SCROLLED_TO)
                        SortedTable(sort, list)
                    }
                }
            }
            waitForIdle()
            val saved = registry.performSave()
            shown = false
            waitForIdle()
            registry = SaveableStateRegistry(restoredValues = saved, canBeSaved = ::fitsBundle)
            sort = SortState("a", SortOrder.DESCENDING)
            shown = true
            waitForIdle()

            assertThat(list.firstVisibleItemIndex).isEqualTo(0)
        }

    @androidx.compose.runtime.Composable
    private fun SortedTable(
        sort: SortState<String>,
        list: LazyListState,
    ) {
        val state = rememberTableState(columns = persistentListOf("a"), initialSort = sort)
        Box(Modifier.size(200.dp)) {
            Table(
                itemsCount = ROWS,
                itemAt = { it },
                state = state,
                columns = columns,
                verticalState = list,
            )
        }
    }

    private companion object {
        const val ROWS = 200
        const val SCROLLED_TO = 50
    }
}

// What an Android Bundle holds, as Compose's Android registry decides it.
private fun fitsBundle(value: Any?): Boolean =
    when (value) {
        null, is String, is Boolean, is Char, is Number -> true

        is SnapshotMutableState<*> -> stateFitsBundle(value)

        is List<*> -> value.all(::fitsBundle)

        // A HashMap is Serializable: the lazy list's own saveable state holder saves one.
        is Map<*, *> -> value.all { (key, item) -> key != null && fitsBundle(key) && fitsBundle(item) }

        else -> false
    }

// A state is saveable when its policy is one of the built-in ones and its value is saveable.
private fun stateFitsBundle(state: SnapshotMutableState<*>): Boolean {
    val policyKnown =
        state.policy === neverEqualPolicy<Any?>() ||
            state.policy === structuralEqualityPolicy<Any?>() ||
            state.policy === referentialEqualityPolicy<Any?>()
    return policyKnown && fitsBundle(state.value)
}
