package ua.wwind.table.interaction

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.utf16CodePoint

/**
 * Whether [this] is the event that carries a typed character on this platform: a separate typed event
 * on the desktop, the key-down elsewhere.
 */
internal expect fun KeyEvent.isTypedCharacterEvent(): Boolean

/** The printable text [this] types, or null: a control key, a shortcut (Ctrl, Cmd) or no character. */
internal fun KeyEvent.typedText(): String? =
    if (isShortcut() || !isTypedCharacterEvent()) null else codePointText(utf16CodePoint)

// AltGr arrives as Ctrl+Alt on Windows; it types characters rather than a shortcut.
private fun KeyEvent.isShortcut(): Boolean = isMetaPressed || (isCtrlPressed && !isAltPressed)

/** [codePoint] as text, or null when it is no printable character. */
private fun codePointText(codePoint: Int): String? =
    when {
        codePoint !in VALID_CODE_POINTS || codePoint in SURROGATES || codePoint == CHAR_UNDEFINED -> {
            null
        }

        codePoint >= SUPPLEMENTARY_START -> {
            val offset = codePoint - SUPPLEMENTARY_START
            charArrayOf(
                (HIGH_SURROGATE_START + (offset shr SURROGATE_BITS)).toChar(),
                (LOW_SURROGATE_START + (offset and SURROGATE_MASK)).toChar(),
            ).concatToString()
        }

        else -> {
            codePoint.toChar().takeUnless { it.isISOControl() || it.isWhitespace() }?.toString()
        }
    }

private val VALID_CODE_POINTS = 1..0x10FFFF
private const val SUPPLEMENTARY_START = 0x10000
private const val HIGH_SURROGATE_START = 0xD800
private const val LOW_SURROGATE_START = 0xDC00
private val SURROGATES = 0xD800..0xDFFF
private const val SURROGATE_BITS = 10
private const val SURROGATE_MASK = 0x3FF

// AWT's KeyEvent.CHAR_UNDEFINED: a key-down that types nothing by itself (a dead key, a modifier).
private const val CHAR_UNDEFINED = 0xFFFF
