package ua.wwind.table.component

import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction

/**
 * A [TextFieldState] driven by a `value` / `onValueChange` pair, where the caller's value is the truth: an edit it
 * rejects or rewrites shows as the caller left it. Pass [inputTransformation] to the field, last in the chain.
 */
@Stable
internal class ValueTextFieldState(
    value: String,
    initialSelection: TextRange,
    initialText: String?,
    private val onValueChange: (String) -> Unit,
) {
    // [initialText] shows in place of [value] and, not being known yet, is reported to the caller.
    val textFieldState =
        if (initialText == null) {
            TextFieldState(value, initialSelection)
        } else {
            TextFieldState(initialText, TextRange(initialText.length))
        }

    // The text both sides have seen: reported to the caller or received from it.
    private var known = value

    private var reports by mutableIntStateOf(0)

    // Reports as the edit happens, so a key right after it (a scanner's Enter) already finds the new value.
    val inputTransformation = InputTransformation { report(asCharSequence().toString()) }

    /** Recomposes the reader after every report, so an edit the caller rejects is undone too. */
    fun observeReports(): Int = reports

    fun report(text: String) {
        if (text == known) return
        known = text
        reports++
        onValueChange(text)
    }

    fun accept(value: String) {
        val text = textFieldState.text.toString()
        // Text not reported yet (an undo) goes to the caller first.
        if (text != known) return
        known = value
        if (text == value) return
        textFieldState.edit {
            val kept = TextRange(selection.start.coerceAtMost(value.length), selection.end.coerceAtMost(value.length))
            replace(0, length, value)
            selection = kept
        }
    }
}

@Composable
internal fun rememberValueTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
    initialSelection: TextRange = TextRange.Zero,
    initialText: String? = null,
): ValueTextFieldState {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val state = remember { ValueTextFieldState(value, initialSelection, initialText) { currentOnValueChange(it) } }
    state.observeReports()
    SideEffect { state.accept(value) }
    // Undo and redo skip input transformations.
    LaunchedEffect(state) {
        snapshotFlow { state.textFieldState.text.toString() }.collect { state.report(it) }
    }
    return state
}

/** The handler that runs the callback [KeyboardActions] has for [imeAction], or `null` for the default action. */
@Composable
internal fun KeyboardActions.toHandler(imeAction: ImeAction): KeyboardActionHandler? {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val action =
        when (imeAction) {
            ImeAction.Done -> onDone
            ImeAction.Go -> onGo
            ImeAction.Next -> onNext
            ImeAction.Previous -> onPrevious
            ImeAction.Search -> onSearch
            ImeAction.Send -> onSend
            else -> null
        } ?: return null
    return KeyboardActionHandler { performDefault ->
        val scope =
            object : KeyboardActionScope {
                override fun defaultKeyboardAction(imeAction: ImeAction) {
                    when (imeAction) {
                        ImeAction.Next -> focusManager.moveFocus(FocusDirection.Next)
                        ImeAction.Previous -> focusManager.moveFocus(FocusDirection.Previous)
                        ImeAction.Done -> keyboard?.hide()
                        else -> performDefault()
                    }
                }
            }
        scope.action()
    }
}
