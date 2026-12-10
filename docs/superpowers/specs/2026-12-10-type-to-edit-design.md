# Type to start editing (spreadsheet style)

Issue #132, split out of #80.

## Intent

Typing a printable character on a selected, editable cell starts editing and puts that character into
the editor, as spreadsheets do. The keystroke must never be lost: starting the edit and dropping the
character is not acceptable.

## Constraints

- Each `editCell` owns its text state (`remember { mutableStateOf(item.x) }`); the table cannot set it.
- Every editable column of the edited row composes its editor at once, so the typed text must be
  addressed to one cell (row + column).
- The character arrives differently per platform: desktop AWT delivers it in a separate `KEY_TYPED`
  event (Compose type `Unknown`, after a `KeyDown` that may carry an undecorated `keyChar`); web,
  Android, iOS and the Compose test input deliver it in the `KeyDown` itself.

## Approaches

1. **One-shot pending input in `TableEditingState`, read through `rememberEditCellInitialInput()`** —
   picked. The table stores the typed text with the cell it was typed on; the cell's editor takes it
   once. Survives re-composition, never re-applies after Tab back or the cell scrolling out and in.
2. A plain `CompositionLocal<String?>` next to `LocalEditCellContext` — rejected: nothing marks it
   used, so an editor that leaves and re-enters the composition applies it again.
3. Start the edit and re-dispatch the key event to the editor once focused — rejected: no portable
   way to re-send a key event, and the focus request lands a frame later.

## Design

- **Key binding.** With no edit active and a cell selected on a row with cells, a typed printable
  character (no Meta, no Ctrl unless AltGr) starts editing the cell when `canStartEditAt` allows it,
  like Enter/F2. Space keeps its row-selection binding. Desktop with a real AWT event uses only the
  `KEY_TYPED` event (dead keys, Shift and layouts resolved); everywhere else the `KeyDown`.
- **Fast typing.** While the edit is active and its pending input has not been taken yet, further
  typed characters are appended to it, so "abc" typed before the editor composes stays "abc".
- **Public API.** `@Composable fun rememberEditCellInitialInput(): String?` — the text typed to start
  editing this cell, or null; returns it to the first editor of that cell that asks and null after.
- **`TableCellTextField`** takes it itself: replaces the value with it, cursor at the end, and reports
  it through `onValueChange`. A read-only or disabled field leaves its value.
- **Custom editors.** Documented pattern: `val typed = rememberEditCellInitialInput()` and seed the
  editor's own state with `typed ?: item.value`, reporting `typed` to the model. Editors that take no
  text (menus, checkboxes) just start editing.
- Only while the table's own focus target holds focus: a focused editor or a control in embedded
  content types its own characters.
- Pending input is dropped when the edit ends, is cancelled or moves to another row, and once the
  editors are in place (none took it), so it never swallows later keys.
- Web: Compose puts the key code in `utf16CodePoint` for non-character keys (ArrowLeft → '%'), so
  only a single-character DOM `key` counts. Desktop off macOS: Alt alone is a shortcut.

## Left to the builder

Test layout, KDoc wording, docs placement in `guides/cell-editing.md`.
