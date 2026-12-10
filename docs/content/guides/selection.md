# Selection

- `SelectionMode.None` (default), `Single`, `Multiple`.
- In Multiple mode, you can handle selection programmatically:

```kotlin
Table(
    itemsCount = items.size,
    itemAt = { index -> items[index] },
    state = state,
    columns = columns,
    onRowClick = { _ -> state.selection.toggleCheck(/* row index comes from key or context */) }
)
```

### Clearing the selection

The focused row (`state.selection.selectedIndex`) and the selected cell (`state.selection.selectedCell`) are kept
by position. When you replace the rows under the same `TableState` — opening a folder of a hierarchical list,
going back up a level — they would point at whatever item now sits at that position. Drop them with
`state.selection.clear()`:

```kotlin
fun openFolder(folder: Folder) {
    rows = folder.children
    state.selection.clear()
}
```

It works in every `SelectionMode` and leaves `checkedIndices` alone: checks are the user's picks, uncheck them
yourself if the rows they point at are gone. An edit in progress is not ended.

### Keyboard

While the table body has focus, **Space** toggles the selected row: its checkmark in `Multiple`, its selection in
`Single`. **Enter** calls `onRowClick` for the row, unless the selected cell can be edited — then it starts
editing (see [Cell editing](cell-editing.md#keyboard)).
