package ua.wwind.table.interaction

import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.type

private val isMacOs = System.getProperty("os.name").orEmpty().startsWith("Mac")

// AWT types the character in KEY_TYPED, with dead keys and the layout applied; the KEY_PRESSED before
// it may carry a raw character too, so it must not count. Events Compose synthesizes (tests) have no
// AWT event and type in their key-down. Off macOS, Alt alone makes a shortcut (a menu mnemonic), while
// macOS Option types characters.
internal actual fun KeyEvent.isTypedCharacterEvent(): Boolean {
    val awtEvent = awtEventOrNull ?: return type == KeyEventType.KeyDown
    val altShortcut = !isMacOs && isAltPressed && !isCtrlPressed
    return awtEvent.id == java.awt.event.KeyEvent.KEY_TYPED && !altShortcut
}
