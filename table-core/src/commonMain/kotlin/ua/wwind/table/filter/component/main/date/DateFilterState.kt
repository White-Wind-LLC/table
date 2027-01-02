package ua.wwind.table.filter.component.main.date

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import ua.wwind.table.filter.component.main.FilterEmission
import ua.wwind.table.filter.component.main.RegisterPendingFilterEdit
import ua.wwind.table.filter.component.main.applyEmission
import ua.wwind.table.filter.component.main.resolveSourceConstraint
import ua.wwind.table.filter.data.FilterConstraint
import ua.wwind.table.filter.data.TableFilterState

/**
 * State holder for date filter components.
 * Manages date selection, constraint selection, and validation.
 */
@Immutable
internal data class DateFilterState(
    val firstDate: LocalDate?,
    val secondDate: LocalDate?,
    val constraint: FilterConstraint,
    val isEditing: Boolean,
    /** Only one date of a BETWEEN range is picked, so the filter can't be applied yet. */
    val isRangeIncomplete: Boolean,
    val onFirstDateChange: (LocalDate?) -> Unit,
    val onSecondDateChange: (LocalDate?) -> Unit,
    val onConstraintChange: (FilterConstraint) -> Unit,
    val applyFilter: () -> Unit,
    val clearFilter: () -> Unit,
)

/**
 * Shared state management for date filters using Derived State Pattern.
 * Provides synchronized state between different filter components.
 *
 * This implementation ensures:
 * - Automatic synchronization between fast and main filters
 * - Support for single date (EQUALS, GT, GTE, LT, LTE) and range (BETWEEN) constraints
 * - Debounced filter updates for performance
 * - Proper handling of external state changes
 *
 * @param externalState Current filter state from the table
 * @param defaultConstraint Default constraint to use if not specified in state
 * @param autoApply Whether to apply changes automatically with debounce
 * @param debounceMs Debounce delay in milliseconds
 * @param isFastFilter Whether this is a fast filter, which keeps [defaultConstraint] until the filter is active
 * @param onStateChange Callback when filter state changes
 * @return DateFilterState containing current values and update functions
 */
@OptIn(FlowPreview::class)
@Composable
internal fun rememberDateFilterState(
    externalState: TableFilterState<LocalDate>?,
    defaultConstraint: FilterConstraint = FilterConstraint.EQUALS,
    autoApply: Boolean = true,
    debounceMs: Long = 300L,
    isFastFilter: Boolean = false,
    onStateChange: (TableFilterState<LocalDate>?) -> Unit,
): DateFilterState {
    // Derived state from external source
    val sourceFirstDate by remember(externalState) {
        derivedStateOf {
            externalState?.values?.getOrNull(0)
        }
    }

    val sourceSecondDate by remember(externalState) {
        derivedStateOf {
            if (externalState?.constraint == FilterConstraint.BETWEEN) {
                externalState.values?.getOrNull(1)
            } else {
                null
            }
        }
    }

    val sourceConstraint by remember(externalState, defaultConstraint) {
        derivedStateOf {
            resolveSourceConstraint(externalState, defaultConstraint, isFastFilter)
        }
    }

    var editingFirstDate by remember { mutableStateOf(sourceFirstDate) }
    var editingSecondDate by remember { mutableStateOf(sourceSecondDate) }
    var editingConstraint by remember { mutableStateOf(sourceConstraint) }
    var isEditing by remember { mutableStateOf(false) }

    val currentOnStateChange = rememberUpdatedState(onStateChange)

    // Sync editing state with external state when not editing
    LaunchedEffect(sourceFirstDate, sourceSecondDate, sourceConstraint) {
        if (!isEditing) {
            editingFirstDate = sourceFirstDate
            editingSecondDate = sourceSecondDate
            editingConstraint = sourceConstraint
        }
    }

    // isEditing stays true only for a half-filled range, keeping it for the user to complete.
    val applyEdit = {
        val emission = resolveDateFilter(editingFirstDate, editingSecondDate, editingConstraint)
        isEditing = !applyEmission(emission, currentOnStateChange.value)
    }

    // Auto-apply with debounce
    if (autoApply) {
        LaunchedEffect(editingFirstDate, editingSecondDate, editingConstraint) {
            if (isEditing) {
                delay(debounceMs)
                applyEdit()
            }
        }
    }

    // An edit still waiting on the debounce when the panel closes is applied, not dropped.
    RegisterPendingFilterEdit(autoApply) {
        if (isEditing) applyEdit()
    }

    return remember(editingFirstDate, editingSecondDate, editingConstraint, isEditing) {
        DateFilterState(
            firstDate = editingFirstDate,
            secondDate = editingSecondDate,
            constraint = editingConstraint,
            isEditing = isEditing,
            isRangeIncomplete =
                resolveDateFilter(editingFirstDate, editingSecondDate, editingConstraint) == FilterEmission.Invalid,
            onFirstDateChange = { newDate ->
                editingFirstDate = newDate
                isEditing = true
            },
            onSecondDateChange = { newDate ->
                editingSecondDate = newDate
                isEditing = true
            },
            onConstraintChange = { newConstraint ->
                editingConstraint = newConstraint
                if (newConstraint != FilterConstraint.BETWEEN) {
                    editingSecondDate = null
                }
                isEditing = true
            },
            applyFilter = applyEdit,
            clearFilter = {
                editingFirstDate = null
                editingSecondDate = null
                currentOnStateChange.value(null)
                isEditing = false
            },
        )
    }
}

/**
 * The values a date filter carries for [constraint], or null when the constraint needs a date the
 * user has not picked yet. Shared by both emit paths — this half never differed between them.
 */
private fun dateFilterValues(
    firstDate: LocalDate?,
    secondDate: LocalDate?,
    constraint: FilterConstraint,
): List<LocalDate>? =
    when (constraint) {
        FilterConstraint.BETWEEN -> {
            if (firstDate != null && secondDate != null) listOf(firstDate, secondDate) else null
        }

        FilterConstraint.IS_NULL, FilterConstraint.IS_NOT_NULL -> {
            emptyList()
        }

        else -> {
            firstDate?.let { listOf(it) }
        }
    }

/**
 * Resolves the current date-filter input into the single [FilterEmission] that both the debounced
 * auto-apply path and the explicit Apply path act on, so the two can never disagree (issue #55).
 *
 * - No date picked clears the filter.
 * - A BETWEEN range with only one of its dates is [FilterEmission.Invalid]: nothing is emitted and the
 *   input is kept so the user can pick the other one.
 */
internal fun resolveDateFilter(
    firstDate: LocalDate?,
    secondDate: LocalDate?,
    constraint: FilterConstraint,
): FilterEmission<LocalDate> {
    val values = dateFilterValues(firstDate, secondDate, constraint)
    val isRangeIncomplete =
        constraint == FilterConstraint.BETWEEN && (firstDate == null) != (secondDate == null)
    return when {
        values != null -> FilterEmission.Apply(TableFilterState(constraint, values))
        isRangeIncomplete -> FilterEmission.Invalid
        else -> FilterEmission.Clear
    }
}
