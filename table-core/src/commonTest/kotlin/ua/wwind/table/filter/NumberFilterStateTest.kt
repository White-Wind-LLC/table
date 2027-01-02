package ua.wwind.table.filter

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import assertk.assertThat
import assertk.assertions.isEqualTo
import ua.wwind.table.filter.component.main.FilterPanelSession
import ua.wwind.table.filter.component.main.LocalFilterPanelSession
import ua.wwind.table.filter.component.main.number.NumberFilterState
import ua.wwind.table.filter.component.main.number.rememberNumberFilterState
import ua.wwind.table.filter.data.FilterConstraint
import ua.wwind.table.filter.data.TableFilterState
import ua.wwind.table.filter.data.TableFilterType
import ua.wwind.table.filter.data.TableFilterType.NumberTableFilter.IntDelegate
import ua.wwind.table.strings.DefaultStrings
import kotlin.test.Test

private const val DEBOUNCE_MS = 300L

/** A half-filled number range is an edit in progress: it neither clears the filter nor resets the panel. */
@OptIn(ExperimentalTestApi::class)
class NumberFilterStateTest {
    private val filter = TableFilterType.NumberTableFilter(delegate = IntDelegate)
    private val greaterThan = TableFilterState(FilterConstraint.GT, listOf(5))
    private val range = TableFilterState(FilterConstraint.BETWEEN, listOf(5, 9))

    private val session = FilterPanelSession()
    private var applied by mutableStateOf<TableFilterState<Int>?>(null)
    private lateinit var state: NumberFilterState<Int>

    private fun ComposeUiTest.showFilter(
        initial: TableFilterState<Int>?,
        autoApply: Boolean = true,
    ) {
        applied = initial
        setContent {
            CompositionLocalProvider(LocalFilterPanelSession provides session) {
                state =
                    rememberNumberFilterState(
                        externalState = applied,
                        filter = filter,
                        strings = DefaultStrings,
                        autoApply = autoApply,
                        debounceMs = DEBOUNCE_MS,
                        onStateChange = { applied = it },
                    )
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.edit(action: NumberFilterState<Int>.() -> Unit) {
        runOnIdle { state.action() }
        waitForIdle()
    }

    private fun ComposeUiTest.passDebounce() {
        mainClock.advanceTimeBy(DEBOUNCE_MS * 2)
        waitForIdle()
    }

    private fun assertInput(
        constraint: FilterConstraint,
        first: String,
        second: String,
    ) {
        assertThat(state.constraint).isEqualTo(constraint)
        assertThat(state.text).isEqualTo(first)
        assertThat(state.secondText).isEqualTo(second)
    }

    @Test
    fun `switching a filled filter to between keeps the value as from`() =
        runComposeUiTest {
            showFilter(greaterThan)

            edit { onConstraintChange(FilterConstraint.BETWEEN) }
            passDebounce()

            assertInput(FilterConstraint.BETWEEN, "5", "")
            assertThat(applied).isEqualTo(greaterThan)

            edit { onSecondTextChange("9") }
            passDebounce()

            assertInput(FilterConstraint.BETWEEN, "5", "9")
            assertThat(applied).isEqualTo(range)
        }

    @Test
    fun `a range with only to keeps it until from is typed`() =
        runComposeUiTest {
            showFilter(range)

            edit { onTextChange("") }
            passDebounce()

            assertInput(FilterConstraint.BETWEEN, "", "9")
            assertThat(applied).isEqualTo(range)

            edit { onTextChange("3") }
            passDebounce()

            assertThat(applied).isEqualTo(TableFilterState(FilterConstraint.BETWEEN, listOf(3, 9)))
        }

    @Test
    fun `apply on a half filled range keeps the input and the filter`() =
        runComposeUiTest {
            showFilter(greaterThan, autoApply = false)

            edit { onConstraintChange(FilterConstraint.BETWEEN) }
            edit { applyFilter() }

            assertInput(FilterConstraint.BETWEEN, "5", "")
            assertThat(applied).isEqualTo(greaterThan)
        }

    @Test
    fun `closing the panel before the debounce keeps the filter of a half filled range`() =
        runComposeUiTest {
            showFilter(greaterThan)

            edit {
                onConstraintChange(FilterConstraint.BETWEEN)
            }
            runOnUiThread { session.applyPending() }

            assertThat(applied).isEqualTo(greaterThan)
        }
}
