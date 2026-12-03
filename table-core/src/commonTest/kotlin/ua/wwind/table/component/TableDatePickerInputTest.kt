package ua.wwind.table.component

import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextRange
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlinx.datetime.LocalDate
import ua.wwind.table.filter.component.main.date.toDatePickerMillis
import ua.wwind.table.strings.DefaultStrings
import ua.wwind.table.strings.StringProvider
import kotlin.test.Test

/** Typing a date in the date picker's text input mode, as the app's `formatDate` shows it. */
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class TableDatePickerInputTest {
    private lateinit var state: DatePickerState

    private val strings =
        object : StringProvider by DefaultStrings {
            @Composable
            override fun formatDate(date: LocalDate): String =
                with(date) {
                    "${day.toString().padStart(2, '0')}.${(month.ordinal + 1).toString().padStart(2, '0')}.$year"
                }
        }

    private val december1 = LocalDate(2026, 12, 1).toDatePickerMillis()

    private fun ComposeUiTest.showPicker(
        initial: Long? = null,
        accepts: (Long) -> Boolean = { true },
    ) = setContent {
        state =
            rememberDatePickerState(
                initialSelectedDateMillis = initial,
                initialDisplayMode = DisplayMode.Input,
                selectableDates =
                    object : SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long): Boolean = accepts(utcTimeMillis)
                    },
            )
        MaterialTheme { TableDatePicker(state, strings) }
    }

    private fun ComposeUiTest.field() = onNode(hasSetTextAction())

    @Test
    fun typed_digits_show_with_separators_and_select_the_date() =
        runComposeUiTest {
            showPicker()
            "01122026".forEach { field().performTextInput(it.toString()) }
            waitForIdle()
            onNodeWithText("01.12.2026").assertIsDisplayed()
            assertThat(state.selectedDateMillis).isEqualTo(december1)
        }

    @Test
    fun a_date_pasted_with_separators_selects_it() =
        runComposeUiTest {
            showPicker()
            field().performTextInput("01.12.2026")
            waitForIdle()
            onNodeWithText("01.12.2026").assertIsDisplayed()
            assertThat(state.selectedDateMillis).isEqualTo(december1)
        }

    @Test
    fun digits_past_the_date_are_dropped() =
        runComposeUiTest {
            showPicker()
            field().performTextInput("0112202699")
            waitForIdle()
            onNodeWithText("01.12.2026").assertIsDisplayed()
        }

    @Test
    fun an_unfinished_date_selects_nothing() =
        runComposeUiTest {
            showPicker(initial = december1)
            onNodeWithText("01.12.2026").assertIsDisplayed()
            field().performTextReplacement("011")
            waitForIdle()
            onNodeWithText("01.1").assertIsDisplayed()
            assertThat(state.selectedDateMillis).isNull()
            field().performTextClearance()
            waitForIdle()
            assertThat(state.selectedDateMillis).isNull()
        }

    @Test
    fun a_digit_typed_mid_date_lands_at_the_caret() =
        runComposeUiTest {
            showPicker()
            field().performTextInput("0112226")
            field().performTextInputSelection(TextRange(5))
            field().performTextInput("0")
            waitForIdle()
            onNodeWithText("01.12.2026").assertIsDisplayed()
        }

    @Test
    fun an_impossible_date_is_an_error() =
        runComposeUiTest {
            showPicker()
            field().performTextInput("31022026")
            waitForIdle()
            onNodeWithText("Enter a valid date").assertIsDisplayed()
            assertThat(state.selectedDateMillis).isNull()
        }

    @Test
    fun a_date_the_picker_does_not_accept_is_an_error() =
        runComposeUiTest {
            showPicker { it != december1 }
            field().performTextInput("01122026")
            waitForIdle()
            onNodeWithText("Date not allowed").assertIsDisplayed()
            assertThat(state.selectedDateMillis).isNull()
        }
}
