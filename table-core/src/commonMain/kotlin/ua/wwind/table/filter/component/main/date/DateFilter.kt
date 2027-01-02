package ua.wwind.table.filter.component.main.date

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.FlowPreview
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import ua.wwind.table.component.TableDatePicker
import ua.wwind.table.component.TableTextField
import ua.wwind.table.component.TableTextFieldDefaults
import ua.wwind.table.filter.component.FilterDropdownField
import ua.wwind.table.filter.component.FilterPanelActions
import ua.wwind.table.filter.component.collectAsEffect
import ua.wwind.table.filter.data.FilterConstraint
import ua.wwind.table.filter.data.TableFilterState
import ua.wwind.table.filter.data.TableFilterType
import ua.wwind.table.filter.data.isNullCheck
import ua.wwind.table.strings.StringProvider
import ua.wwind.table.strings.UiString
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(FlowPreview::class, ExperimentalTime::class)
@Suppress("LongParameterList")
@Composable
internal fun DateFilter(
    filter: TableFilterType.DateTableFilter,
    state: TableFilterState<LocalDate>,
    onClose: () -> Unit,
    strings: StringProvider,
    autoApplyFilters: Boolean,
    autoFilterDebounce: Long,
    onChange: (TableFilterState<LocalDate>?) -> Unit,
) {
    val dateFilterState =
        rememberDateFilterState(
            externalState = state,
            defaultConstraint = filter.constraints.first(),
            autoApply = autoApplyFilters,
            debounceMs = autoFilterDebounce,
            onStateChange = onChange,
        )

    val isNullConstraint = dateFilterState.constraint.isNullCheck()
    val isBetween = dateFilterState.constraint == FilterConstraint.BETWEEN

    FilterDropdownField(
        currentValue = dateFilterState.constraint,
        getTitle = { c -> strings.get(c.toUiString()) },
        values = filter.constraints,
        onClick = { dateFilterState.onConstraintChange(it) },
        label = strings.get(UiString.FilterConditionLabel),
    )

    if (!isNullConstraint) {
        DateFields(dateFilterState, isBetween, strings)
    }

    FilterPanelActions(
        onClose = onClose,
        onApply = { dateFilterState.applyFilter() },
        onClear = { dateFilterState.clearFilter() },
        autoApplyFilters = autoApplyFilters,
        enabled = !dateFilterState.isRangeIncomplete,
        strings = strings,
    )
}

/** The date field (or From/To pair) with a message under them while the pair lacks one date. */
@Composable
private fun DateFields(
    dateFilterState: DateFilterState,
    isBetween: Boolean,
    strings: StringProvider,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The operator is shown right above, so a single date is just "Date"; a range needs From/To.
            val firstLabel = if (isBetween) UiString.FilterRangeFromPlaceholder else UiString.FilterDateLabel
            DateField(
                value = dateFilterState.firstDate,
                onDateSelect = dateFilterState.onFirstDateChange,
                modifier = Modifier.weight(1f),
                label = { Text(strings.get(firstLabel), maxLines = 1) },
                onClear = { dateFilterState.onFirstDateChange(null) },
                strings = strings,
                isError = dateFilterState.isRangeIncomplete,
            )

            if (isBetween) {
                DateField(
                    value = dateFilterState.secondDate,
                    onDateSelect = dateFilterState.onSecondDateChange,
                    modifier = Modifier.weight(1f),
                    label = { Text(strings.get(UiString.FilterRangeToPlaceholder), maxLines = 1) },
                    onClear = { dateFilterState.onSecondDateChange(null) },
                    strings = strings,
                    isError = dateFilterState.isRangeIncomplete,
                )
            }
        }
        if (dateFilterState.isRangeIncomplete) {
            Text(
                text = strings.get(UiString.FilterErrorRangeIncomplete),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Composable
internal fun DateField(
    value: LocalDate?,
    onDateSelect: (LocalDate) -> Unit,
    strings: StringProvider,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    onClear: () -> Unit = {},
    dateValidator: (Long) -> Boolean = { true },
    contentPadding: PaddingValues = TableTextFieldDefaults.contentPadding(),
    showBorder: Boolean = true,
    isError: Boolean = false,
) {
    var showDatePickerDialog by remember {
        mutableStateOf(false)
    }

    val interactionSource = remember { MutableInteractionSource() }
    interactionSource.interactions.collectAsEffect {
        if (it is PressInteraction.Release) showDatePickerDialog = true
    }

    val datePickerState =
        rememberDatePickerState(
            initialSelectedDateMillis = value?.toDatePickerMillis(),
            yearRange = IntRange(1, 2100),
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long): Boolean = dateValidator(utcTimeMillis)
                },
        )

    TableTextField(
        value = value?.let { strings.formatDate(it) }.orEmpty(),
        onValueChange = {},
        label = label,
        placeholder = {
            Text(text = strings.get(UiString.DatePickerSelectDate), maxLines = 1)
        },
        readOnly = true,
        interactionSource = interactionSource,
        modifier = modifier,
        singleLine = true,
        isError = isError,
        contentPadding = contentPadding,
        showBorder = showBorder,
    )

    if (showDatePickerDialog) {
        val confirmEnabled by remember { derivedStateOf { datePickerState.selectedDateMillis != null } }
        DatePickerDialog(
            onDismissRequest = {
                showDatePickerDialog = false
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDatePickerDialog = false
                        datePickerState.selectedDateMillis?.let {
                            onDateSelect(datePickerMillisToLocalDate(it))
                        }
                    },
                    enabled = confirmEnabled,
                ) {
                    Text(strings.get(UiString.DatePickerConfirm))
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            showDatePickerDialog = false
                            onClear()
                        },
                    ) {
                        Text(strings.get(UiString.DatePickerClear))
                    }
                    TextButton(
                        onClick = {
                            showDatePickerDialog = false
                        },
                    ) {
                        Text(strings.get(UiString.DatePickerCancel))
                    }
                }
            },
        ) {
            TableDatePicker(state = datePickerState, strings = strings)
        }
    }
}

// DatePickerState works in UTC midnights; reading them in the system zone shifts the day west of UTC.
@OptIn(ExperimentalTime::class)
internal fun LocalDate.toDatePickerMillis(): Long = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

@OptIn(ExperimentalTime::class)
internal fun datePickerMillisToLocalDate(millis: Long): LocalDate =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
