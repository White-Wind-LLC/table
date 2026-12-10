package ua.wwind.table.interaction

import androidx.compose.ui.dom.domEventOrNull
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type

// For a key that types nothing ("ArrowLeft", "Enter") Compose puts the key code in the code point (37 for
// ArrowLeft reads as '%'), so only a single character in the DOM key counts. Synthesized events have no
// DOM event.
internal actual fun KeyEvent.isTypedCharacterEvent(): Boolean =
    type == KeyEventType.KeyDown && domEventOrNull?.key?.isSingleCharacter() != false

private fun String.isSingleCharacter(): Boolean = length == 1 || (length == 2 && this[0].isHighSurrogate())
