package ua.wwind.table.filter.component.main.enumm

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
import ua.wwind.table.filter.component.main.FilterEmission
import ua.wwind.table.filter.component.main.RegisterPendingFilterEdit
import ua.wwind.table.filter.component.main.applyEmission
import ua.wwind.table.filter.component.main.resolveSourceConstraint
import ua.wwind.table.filter.data.FilterConstraint
import ua.wwind.table.filter.data.TableFilterState
import ua.wwind.table.filter.data.isNullCheck

/**
 * State holder for enum filter components.
 * Manages single or multiple selection based on constraint.
 */
@Immutable
internal data class EnumFilterState<T : Enum<T>>(
    val selectedValues: List<T>,
    val constraint: FilterConstraint,
    val isEditing: Boolean,
    val onSingleValueChange: (T?) -> Unit,
    val onMultiValueToggle: (T) -> Unit,
    val onMultiValuesSet: (values: List<T>, selected: Boolean) -> Unit,
    val onConstraintChange: (FilterConstraint) -> Unit,
    val applyFilter: () -> Unit,
    val clearFilter: () -> Unit,
)

/**
 * Shared state management for enum filters using Derived State Pattern.
 * Provides synchronized state between different filter components.
 *
 * This implementation ensures:
 * - Automatic synchronization between fast and main filters
 * - Support for single selection (EQUALS/NOT_EQUALS constraint) and multiple selection (IN/NOT_IN)
 * - Debounced filter updates for performance
 * - Proper handling of external state changes
 *
 * @param externalState Current filter state from the table
 * @param defaultConstraint Default constraint to use (EQUALS for fast filters)
 * @param autoApply Whether to apply changes automatically with debounce
 * @param debounceMs Debounce delay in milliseconds
 * @param onStateChange Callback when filter state changes
 * @return EnumFilterState containing current values and update functions
 */
@OptIn(FlowPreview::class)
@Composable
internal fun <T : Enum<T>> rememberEnumFilterState(
    externalState: TableFilterState<*>?,
    defaultConstraint: FilterConstraint = FilterConstraint.EQUALS,
    autoApply: Boolean = true,
    debounceMs: Long = 300L,
    isFastFilter: Boolean = false,
    onStateChange: (TableFilterState<*>?) -> Unit,
): EnumFilterState<T> {
    val sourceValues by remember(externalState) {
        derivedStateOf {
            @Suppress("UNCHECKED_CAST")
            (externalState?.values as? List<T>).orEmpty()
        }
    }

    val sourceConstraint by remember(externalState, defaultConstraint) {
        derivedStateOf {
            resolveSourceConstraint(externalState, defaultConstraint, isFastFilter)
        }
    }

    var editingValues by remember { mutableStateOf(sourceValues) }
    var editingConstraint by remember { mutableStateOf(sourceConstraint) }
    var isEditing by remember { mutableStateOf(false) }

    val currentOnStateChange = rememberUpdatedState(onStateChange)

    LaunchedEffect(sourceValues, sourceConstraint) {
        if (!isEditing) {
            editingValues = sourceValues
            editingConstraint = sourceConstraint
        }
    }

    if (autoApply) {
        LaunchedEffect(editingValues, editingConstraint) {
            if (isEditing) {
                delay(debounceMs)
                isEditing = false
                applyEmission(resolveEnumFilter(editingValues, editingConstraint), currentOnStateChange.value)
            }
        }
    }

    // An edit still waiting on the debounce when the panel closes is applied, not dropped.
    RegisterPendingFilterEdit(autoApply) {
        if (isEditing) {
            isEditing = false
            applyEmission(resolveEnumFilter(editingValues, editingConstraint), currentOnStateChange.value)
        }
    }

    return remember(editingValues, editingConstraint, isEditing) {
        EnumFilterState(
            selectedValues = editingValues,
            constraint = editingConstraint,
            isEditing = isEditing,
            onSingleValueChange = { newValue ->
                editingValues = if (newValue != null) listOf(newValue) else emptyList()
                isEditing = true
            },
            onMultiValueToggle = { item ->
                editingValues =
                    if (editingValues.contains(item)) {
                        editingValues - item
                    } else {
                        editingValues + item
                    }
                isEditing = true
            },
            onMultiValuesSet = { values, selected ->
                val updated = setEnumValues(editingValues, values, selected)
                if (updated != editingValues) {
                    editingValues = updated
                    isEditing = true
                }
            },
            onConstraintChange = { newConstraint ->
                editingConstraint = newConstraint
                if (newConstraint == FilterConstraint.EQUALS || newConstraint == FilterConstraint.NOT_EQUALS) {
                    editingValues = editingValues.take(1)
                }
                if (newConstraint == FilterConstraint.IS_NULL || newConstraint == FilterConstraint.IS_NOT_NULL) {
                    editingValues = emptyList()
                }
                isEditing = true
            },
            applyFilter = {
                applyEmission(resolveEnumFilter(editingValues, editingConstraint), currentOnStateChange.value)
                isEditing = false
            },
            clearFilter = {
                editingValues = emptyList()
                currentOnStateChange.value(null)
                isEditing = false
            },
        )
    }
}

/**
 * Resolves the current enum selection into the single [FilterEmission] that both the debounced
 * auto-apply path and the explicit Apply path act on, so the two can never disagree (issue #55).
 *
 * An empty selection clears the filter, except for IS_NULL/IS_NOT_NULL, which carry no values and so
 * stay applied on an empty selection.
 */
internal fun <T : Enum<T>> resolveEnumFilter(
    editingValues: List<T>,
    constraint: FilterConstraint,
): FilterEmission<T> {
    if (editingValues.isEmpty() && !constraint.isNullCheck()) {
        return FilterEmission.Clear
    }
    val valuesToSend =
        when (constraint) {
            FilterConstraint.IS_NULL, FilterConstraint.IS_NOT_NULL -> null
            else -> editingValues.takeIf { it.isNotEmpty() }
        }
    return FilterEmission.Apply(TableFilterState(constraint, valuesToSend))
}

/**
 * Checks ([selected]) or unchecks every value of [values] in the [current] multi-selection, as the
 * Select all / None actions of the enum filter do (issue #104). Values outside [values] keep their
 * state; newly checked values are appended in the order given.
 */
internal fun <T : Enum<T>> setEnumValues(
    current: List<T>,
    values: List<T>,
    selected: Boolean,
): List<T> =
    if (selected) {
        current + values.filterNot { it in current }
    } else {
        current - values.toSet()
    }
