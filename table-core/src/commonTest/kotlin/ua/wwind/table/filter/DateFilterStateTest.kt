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
import assertk.assertions.isNull
import kotlinx.datetime.LocalDate
import ua.wwind.table.filter.component.main.FilterPanelSession
import ua.wwind.table.filter.component.main.LocalFilterPanelSession
import ua.wwind.table.filter.component.main.date.DateFilterState
import ua.wwind.table.filter.component.main.date.rememberDateFilterState
import ua.wwind.table.filter.data.FilterConstraint
import ua.wwind.table.filter.data.TableFilterState
import kotlin.test.Test

private const val DEBOUNCE_MS = 300L

/** A half-filled date range is an edit in progress: it neither clears the filter nor resets the panel. */
@OptIn(ExperimentalTestApi::class)
class DateFilterStateTest {
    private val from = LocalDate(2027, 1, 1)
    private val to = LocalDate(2027, 1, 31)
    private val greaterThan = TableFilterState(FilterConstraint.GT, listOf(from))
    private val range = TableFilterState(FilterConstraint.BETWEEN, listOf(from, to))

    private val session = FilterPanelSession()
    private var applied by mutableStateOf<TableFilterState<LocalDate>?>(null)
    private lateinit var state: DateFilterState

    private fun ComposeUiTest.showFilter(
        initial: TableFilterState<LocalDate>?,
        autoApply: Boolean = true,
    ) {
        applied = initial
        setContent {
            CompositionLocalProvider(LocalFilterPanelSession provides session) {
                state =
                    rememberDateFilterState(
                        externalState = applied,
                        autoApply = autoApply,
                        debounceMs = DEBOUNCE_MS,
                        onStateChange = { applied = it },
                    )
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.edit(action: DateFilterState.() -> Unit) {
        runOnIdle { state.action() }
        waitForIdle()
    }

    private fun ComposeUiTest.passDebounce() {
        mainClock.advanceTimeBy(DEBOUNCE_MS * 2)
        waitForIdle()
    }

    private fun assertInput(
        constraint: FilterConstraint,
        first: LocalDate?,
        second: LocalDate?,
    ) {
        assertThat(state.constraint).isEqualTo(constraint)
        assertThat(state.firstDate).isEqualTo(first)
        assertThat(state.secondDate).isEqualTo(second)
    }

    @Test
    fun `switching a dated filter to between keeps the date as from`() =
        runComposeUiTest {
            showFilter(greaterThan)

            edit { onConstraintChange(FilterConstraint.BETWEEN) }
            passDebounce()

            assertInput(FilterConstraint.BETWEEN, from, null)
            assertThat(applied).isEqualTo(greaterThan)

            edit { onSecondDateChange(to) }
            passDebounce()

            assertInput(FilterConstraint.BETWEEN, from, to)
            assertThat(applied).isEqualTo(range)
        }

    @Test
    fun `a range with only to keeps it until from is picked`() =
        runComposeUiTest {
            showFilter(range)

            edit { onFirstDateChange(null) }
            passDebounce()

            assertInput(FilterConstraint.BETWEEN, null, to)
            assertThat(applied).isEqualTo(range)

            val earlier = LocalDate(2026, 12, 1)
            edit { onFirstDateChange(earlier) }
            passDebounce()

            assertThat(applied).isEqualTo(TableFilterState(FilterConstraint.BETWEEN, listOf(earlier, to)))
        }

    @Test
    fun `apply on a half filled range keeps the input and the filter`() =
        runComposeUiTest {
            showFilter(greaterThan, autoApply = false)

            edit { onConstraintChange(FilterConstraint.BETWEEN) }
            edit { applyFilter() }

            assertInput(FilterConstraint.BETWEEN, from, null)
            assertThat(applied).isEqualTo(greaterThan)

            edit { onSecondDateChange(to) }
            edit { applyFilter() }

            assertThat(applied).isEqualTo(range)
        }

    @Test
    fun `closing the panel before the debounce keeps the filter of a half filled range`() =
        runComposeUiTest {
            showFilter(greaterThan)
            mainClock.autoAdvance = false

            runOnUiThread {
                state.onConstraintChange(FilterConstraint.BETWEEN)
                session.applyPending()
            }

            assertThat(applied).isEqualTo(greaterThan)
        }

    @Test
    fun `clearing a half filled range clears the filter and the input`() =
        runComposeUiTest {
            showFilter(greaterThan)
            edit { onConstraintChange(FilterConstraint.BETWEEN) }
            passDebounce()

            edit { clearFilter() }
            passDebounce()

            assertInput(FilterConstraint.EQUALS, null, null)
            assertThat(applied).isNull()
        }

    @Test
    fun `emptying both dates of a range clears the filter`() =
        runComposeUiTest {
            showFilter(range)

            edit { onFirstDateChange(null) }
            edit { onSecondDateChange(null) }
            passDebounce()

            assertThat(applied).isNull()
        }

    @Test
    fun `switching from between back to a single date applies from`() =
        runComposeUiTest {
            showFilter(range)

            edit { onConstraintChange(FilterConstraint.LT) }
            passDebounce()

            assertInput(FilterConstraint.LT, from, null)
            assertThat(applied).isEqualTo(TableFilterState(FilterConstraint.LT, listOf(from)))
        }

    @Test
    fun `switching a half filled range back to a single date applies from`() =
        runComposeUiTest {
            showFilter(greaterThan)
            edit { onConstraintChange(FilterConstraint.BETWEEN) }
            passDebounce()

            edit { onConstraintChange(FilterConstraint.LT) }
            passDebounce()

            assertThat(applied).isEqualTo(TableFilterState(FilterConstraint.LT, listOf(from)))
        }
}
