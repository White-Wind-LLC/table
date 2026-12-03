package ua.wwind.table.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerFormatter
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import ua.wwind.table.filter.component.main.date.datePickerMillisToLocalDate
import ua.wwind.table.filter.component.main.date.toDatePickerMillis
import ua.wwind.table.icon.TableIcons
import ua.wwind.table.platform.DateInputFormat
import ua.wwind.table.platform.platformDatePattern
import ua.wwind.table.strings.StringProvider
import ua.wwind.table.strings.UiString

/**
 * Material 3's [DatePicker] whose text input mode takes the date in the order and separators
 * [StringProvider.formatDate] shows it with. Material's own text input mode follows the platform locale
 * instead (`MM/DD/YYYY` on an English system), so a table showing `01.12.2026` would read a typed
 * `01.12.2026` as January 12.
 *
 * Toggle between the calendar and the text field with the button next to the headline; the mode lives
 * in [DatePickerState.displayMode].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun TableDatePicker(
    state: DatePickerState,
    strings: StringProvider,
    modifier: Modifier = Modifier,
    colors: DatePickerColors = DatePickerDefaults.colors(),
) {
    val dateFormatter = remember { DatePickerDefaults.dateFormatter() }
    if (state.displayMode == DisplayMode.Input) {
        DateTextInput(state, strings, dateFormatter, colors, modifier)
    } else {
        DatePicker(
            state = state,
            modifier = modifier,
            dateFormatter = dateFormatter,
            colors = colors,
            headline = { HeadlineWithModeToggle(state, strings, dateFormatter, colors) },
            showModeToggle = false,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeadlineWithModeToggle(
    state: DatePickerState,
    strings: StringProvider,
    dateFormatter: DatePickerFormatter,
    colors: DatePickerColors,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DatePickerDefaults.DatePickerHeadline(
            selectedDateMillis = state.selectedDateMillis,
            displayMode = state.displayMode,
            dateFormatter = dateFormatter,
            modifier = Modifier.weight(1f).padding(start = 24.dp, end = 12.dp, bottom = 12.dp),
            contentColor = colors.headlineContentColor,
        )
        val toText = state.displayMode == DisplayMode.Picker
        CompositionLocalProvider(LocalContentColor provides colors.headlineContentColor) {
            IconButton(
                onClick = { state.displayMode = if (toText) DisplayMode.Input else DisplayMode.Picker },
                modifier = Modifier.padding(end = 12.dp, bottom = 12.dp),
            ) {
                Icon(
                    painter = painterResource(if (toText) TableIcons.Edit else TableIcons.DateRange),
                    contentDescription =
                        strings.get(
                            if (toText) UiString.DatePickerSwitchToTextInput else UiString.DatePickerSwitchToCalendar,
                        ),
                )
            }
        }
    }
}

// Laid out like Material's text input mode: title, headline with the toggle, divider, field.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTextInput(
    state: DatePickerState,
    strings: StringProvider,
    dateFormatter: DatePickerFormatter,
    colors: DatePickerColors,
    modifier: Modifier = Modifier,
) {
    val sample = strings.formatDate(DateInputFormat.SAMPLE)
    val format = remember(sample) { DateInputFormat.of(sample) ?: DateInputFormat(platformDatePattern(null)) }
    Column(modifier.sizeIn(minWidth = 360.dp).background(colors.containerColor)) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            DatePickerDefaults.DatePickerTitle(
                displayMode = DisplayMode.Input,
                modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                contentColor = colors.titleContentColor,
            )
            ProvideTextStyle(MaterialTheme.typography.headlineLarge) {
                HeadlineWithModeToggle(state, strings, dateFormatter, colors)
            }
        }
        HorizontalDivider(color = colors.dividerColor)
        DateTextField(state, format, strings)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTextField(
    state: DatePickerState,
    format: DateInputFormat,
    strings: StringProvider,
) {
    var digits by remember {
        mutableStateOf(
            state.selectedDateMillis?.let { format.digitsOf(datePickerMillisToLocalDate(it)) }.orEmpty(),
        )
    }
    val fieldState =
        rememberValueTextFieldState(
            value = digits,
            onValueChange = { next ->
                digits = next
                val date = format.parse(next)
                val millis = date?.toDatePickerMillis()?.takeIf { state.accepts(it, date.year) }
                state.selectedDateMillis = millis
                if (millis != null) state.displayedMonthMillis = millis
            },
            initialSelection = TextRange(digits.length),
        )
    val typed = format.parse(digits)
    val error =
        when {
            digits.length < format.maxDigits -> null
            typed == null -> strings.get(UiString.DatePickerInvalidDate)
            !state.accepts(typed.toDatePickerMillis(), typed.year) -> strings.get(UiString.DatePickerDateNotAllowed)
            else -> null
        }
    val label = strings.get(UiString.FilterDateLabel)
    val focusRequester = remember { FocusRequester() }
    OutlinedTextField(
        state = fieldState.textFieldState,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 16.dp)
                .focusRequester(focusRequester)
                .semantics { if (error != null) error(error) },
        label = {
            Text(label, modifier = Modifier.semantics { contentDescription = "$label, ${format.placeholder}" })
        },
        placeholder = { Text(format.placeholder, modifier = Modifier.clearAndSetSemantics {}) },
        supportingText = error?.let { { Text(it) } },
        isError = error != null,
        inputTransformation = remember(format) { DigitsOnly(format.maxDigits).then(fieldState.inputTransformation) },
        outputTransformation = remember(format) { DateSeparators(format) },
        keyboardOptions =
            KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
        lineLimits = TextFieldLineLimits.SingleLine,
    )
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun DatePickerState.accepts(
    millis: Long,
    year: Int,
): Boolean = year in yearRange && selectableDates.isSelectableYear(year) && selectableDates.isSelectableDate(millis)

// Separators typed or pasted with the date are dropped: [DateSeparators] shows them.
private class DigitsOnly(
    private val max: Int,
) : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        for (i in length - 1 downTo 0) {
            if (charAt(i) !in '0'..'9') delete(i, i + 1)
        }
        if (length > max) delete(max, length)
    }
}

private class DateSeparators(
    private val format: DateInputFormat,
) : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        format.separators(length).forEach { (offset, text) -> insert(offset, text) }
    }
}
