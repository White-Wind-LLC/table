package ua.wwind.table.filter

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import ua.wwind.table.filter.component.main.date.DateField
import ua.wwind.table.strings.DefaultStrings
import ua.wwind.table.strings.StringProvider
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class DateFieldTest {
    // An app showing dates as dd.MM.yyyy whatever the system locale (the test JVM runs en-US).
    private val dottedStrings =
        object : StringProvider by DefaultStrings {
            @Composable
            override fun formatDate(date: LocalDate): String =
                "${date.day.pad()}.${date.month.number.pad()}.${date.year}"
        }

    private fun ComposeUiTest.openPicker(
        value: LocalDate?,
        onSelect: (LocalDate) -> Unit = {},
    ) {
        setContent {
            MaterialTheme {
                DateField(
                    value = value,
                    onDateSelect = onSelect,
                    strings = dottedStrings,
                    modifier = Modifier.testTag("field"),
                )
            }
        }
        onNodeWithTag("field").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.dateInput() = onNode(hasSetTextAction())

    @Test
    fun `month arrows are enabled on first open`() =
        runComposeUiTest {
            openPicker(LocalDate(2026, 12, 1))

            onNodeWithContentDescription("Change to previous month").assertIsEnabled()
            onNodeWithContentDescription("Change to next month").assertIsEnabled()
        }

    @Test
    fun `text input takes the date as the table shows it`() =
        runComposeUiTest {
            var selected: LocalDate? = null
            openPicker(null) { selected = it }

            onNodeWithContentDescription("Switch to text input mode").performClick()
            onNodeWithContentDescription("Date, DD.MM.YYYY").assertExists()
            dateInput().performTextInput("01.12.2026")
            onNodeWithText("Confirm").assertIsEnabled().performClick()

            assertThat(selected).isEqualTo(LocalDate(2026, 12, 1))
        }

    @Test
    fun `text input starts from the selected date in the shown format`() =
        runComposeUiTest {
            openPicker(LocalDate(2026, 12, 1))

            onNodeWithContentDescription("Switch to text input mode").performClick()

            dateInput().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, "01.12.2026".annotated()))
        }

    @Test
    fun `an impossible date shows an error and blocks confirm`() =
        runComposeUiTest {
            openPicker(null)

            onNodeWithContentDescription("Switch to text input mode").performClick()
            dateInput().performTextInput("31022026")

            onNodeWithText("Enter a valid date").assertExists()
            onNodeWithText("Confirm").assertIsNotEnabled()

            dateInput().performTextReplacement("28022026")
            onNodeWithText("Confirm").assertIsEnabled()
        }

    @Test
    fun `the calendar shows the typed month after switching back`() =
        runComposeUiTest {
            openPicker(null)

            onNodeWithContentDescription("Switch to text input mode").performClick()
            dateInput().performTextInput("15032024")
            onNodeWithContentDescription("Switch to calendar input mode").performClick()

            onNodeWithContentDescription("Change to previous month").assertExists()
            onNodeWithText("March 2024", substring = true).assertExists()
        }

    private fun String.annotated() =
        androidx.compose.ui.text
            .AnnotatedString(this)

    private fun Int.pad(): String = toString().padStart(2, '0')
}
