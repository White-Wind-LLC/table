package ua.wwind.table.interaction

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type

internal actual fun KeyEvent.isTypedCharacterEvent(): Boolean = type == KeyEventType.KeyDown
