package ua.wwind.table.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import ua.wwind.table.component.body.LocalEditCellContext
import ua.wwind.table.state.LocalTableState

/**
 * The text typed to start editing this cell, or null when the edit started another way (Enter, F2,
 * a click) or the text was already taken.
 *
 * Typing a printable character on a selected, editable cell starts editing it, as in a spreadsheet;
 * the character must then replace the cell's value, or the keystroke is lost. The text is handed out
 * once, to the first editor of that cell that asks, and kept across recompositions; an editor that
 * leaves and re-enters the composition (Tab back, scrolling) gets null.
 *
 * [TableCellTextField] and [TableCellTextFieldWithTooltipError] already read it: they replace their
 * value with it, put the cursor after it and report it through `onValueChange`. A custom editor that
 * holds its own text seeds that text with it and reports it to the model:
 * ```kotlin
 * editCell { person, _, onComplete ->
 *     val typed = rememberEditCellInitialInput()
 *     var text by remember(person) { mutableStateOf(typed ?: person.name) }
 *     DisposableEffect(Unit) {
 *         typed?.let { onEvent(UpdateName(it)) }
 *         onDispose {}
 *     }
 *     MyField(text, onTextChange = { text = it }, modifier = Modifier.syncEditCellFocus())
 * }
 * ```
 * An editor that takes no text (a menu, a checkbox) can ignore it.
 *
 * Outside an edit cell it returns null.
 */
@Composable
public fun rememberEditCellInitialInput(): String? {
    val context = LocalEditCellContext.current ?: return null
    val tableState = LocalTableState.current
    return remember(context) { tableState.editing.typedInput.take(context.rowIndex, context.columnAsAny) }
}
