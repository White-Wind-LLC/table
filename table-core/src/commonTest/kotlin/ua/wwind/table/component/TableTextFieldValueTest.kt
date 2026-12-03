package ua.wwind.table.component

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import ua.wwind.table.platform.getPlatform
import ua.wwind.table.platform.isNonMobile
import kotlin.test.Test

/** `value` stays the truth: the field shows what the caller makes of an edit. */
@OptIn(ExperimentalTestApi::class)
class TableTextFieldValueTest {
    private var value by mutableStateOf("")
    private val reported = mutableListOf<String>()

    private fun ComposeUiTest.showField(
        singleLine: Boolean = true,
        keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
        keyboardActions: KeyboardActions = KeyboardActions.Default,
        edit: (String) -> String = { it },
    ) = setContent {
        MaterialTheme {
            TableTextField(
                value = value,
                onValueChange = {
                    reported += it
                    value = edit(it)
                },
                modifier = Modifier.testTag(FIELD),
                placeholder = { Text("hint") },
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
            )
        }
    }

    private fun ComposeUiTest.field() = onNodeWithTag(FIELD)

    @Test
    fun an_edit_reaches_the_caller_once() =
        runComposeUiTest {
            showField()
            field().performTextInput("a")
            field().performTextInput("b")
            waitForIdle()
            assertThat(reported).containsExactly("a", "ab")
            field().assertTextEquals("ab", includeEditableText = true)
        }

    @Test
    fun two_edits_before_a_recomposition_both_reach_the_caller() =
        runComposeUiTest {
            showField()
            field().performClick()
            mainClock.autoAdvance = false
            field().performTextInput("a")
            field().performTextInput("b")
            mainClock.autoAdvance = true
            waitForIdle()
            assertThat(value).isEqualTo("ab")
            field().assertTextEquals("ab", includeEditableText = true)
        }

    @Test
    fun a_rejected_edit_is_undone() =
        runComposeUiTest {
            value = "1"
            showField { if (it.all(Char::isDigit)) it else value }
            field().performTextInputSelection(TextRange(1))
            field().performTextInput("x")
            waitForIdle()
            field().assertTextEquals("1", includeEditableText = true)
            field().performTextInput("2")
            waitForIdle()
            assertThat(value).isEqualTo("12")
        }

    @Test
    fun a_rewritten_edit_is_shown_and_not_reported_back() =
        runComposeUiTest {
            showField { it.uppercase() }
            field().performTextInput("a")
            waitForIdle()
            field().performTextInput("b")
            waitForIdle()
            field().assertTextEquals("AB", includeEditableText = true)
            assertThat(reported).containsExactly("a", "Ab")
        }

    @Test
    fun a_rewritten_edit_keeps_the_caret_in_place() =
        runComposeUiTest {
            value = "AD"
            showField { it.uppercase() }
            field().performTextInputSelection(TextRange(1))
            field().performTextInput("b")
            waitForIdle()
            field().performTextInput("c")
            waitForIdle()
            assertThat(value).isEqualTo("ABCD")
        }

    @Test
    fun a_value_set_by_the_caller_is_shown_and_not_reported() =
        runComposeUiTest {
            showField()
            field().performClick()
            value = "set"
            waitForIdle()
            field().assertTextEquals("set", includeEditableText = true)
            assertThat(reported).isEmpty()
        }

    @Test
    fun clearing_and_replacing_reach_the_caller() =
        runComposeUiTest {
            value = "old"
            showField()
            field().performTextReplacement("new")
            waitForIdle()
            field().performTextClearance()
            waitForIdle()
            assertThat(reported).containsExactly("new", "")
        }

    @Test
    fun the_placeholder_shows_in_an_empty_field() =
        runComposeUiTest {
            showField()
            field().performClick()
            onNodeWithText("hint").assertIsDisplayed()
        }

    @Test
    fun the_ime_action_runs_its_keyboard_action() =
        runComposeUiTest {
            var done = 0
            showField(
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done++ }),
            )
            field().performClick()
            field().performImeAction()
            waitForIdle()
            assertThat(done).isEqualTo(1)
        }

    @Test
    fun a_line_break_stays_in_a_multi_line_field() =
        runComposeUiTest {
            showField(singleLine = false)
            field().performTextInput("a\nb")
            waitForIdle()
            assertThat(value).isEqualTo("a\nb")
        }

    @Test
    fun an_undo_reaches_the_caller() =
        runComposeUiTest {
            if (!getPlatform().isNonMobile()) return@runComposeUiTest
            showField()
            field().performClick()
            field().performTextInput("a")
            waitForIdle()
            // The shortcut is Cmd+Z or Ctrl+Z, depending on the machine; the other one does nothing.
            listOf(Key.MetaLeft, Key.CtrlLeft).forEach { modifier ->
                field().performKeyInput { withKeyDown(modifier) { pressKey(Key.Z) } }
            }
            waitForIdle()
            assertThat(value).isEqualTo("")
        }

    @Test
    fun an_output_transformation_changes_only_what_is_shown() =
        runComposeUiTest {
            setContent {
                MaterialTheme {
                    TableTextField(
                        value = value,
                        onValueChange = { value = it },
                        modifier = Modifier.testTag(FIELD),
                        outputTransformation = { append(" kg") },
                    )
                }
            }
            field().performTextInput("5")
            waitForIdle()
            assertThat(value).isEqualTo("5")
            field().assertTextEquals("5 kg", includeEditableText = true)
        }

    @Suppress("DEPRECATION")
    @Test
    fun the_deprecated_overload_still_applies_a_visual_transformation() =
        runComposeUiTest {
            setContent {
                MaterialTheme {
                    TableTextField(
                        value = value,
                        onValueChange = { value = it },
                        modifier = Modifier.testTag(FIELD),
                        visualTransformation = PasswordVisualTransformation('*'),
                    )
                }
            }
            field().performTextInput("abc")
            waitForIdle()
            assertThat(value).isEqualTo("abc")
            field().assertTextEquals("***", includeEditableText = true)
        }

    private companion object {
        const val FIELD = "field"
    }
}
