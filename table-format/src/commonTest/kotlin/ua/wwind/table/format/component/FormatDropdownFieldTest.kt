package ua.wwind.table.format.component

import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlinx.collections.immutable.toImmutableList
import ua.wwind.table.format.scrollbar.VerticalScrollbarRenderer
import ua.wwind.table.strings.DefaultStrings
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class FormatDropdownFieldTest {
    private enum class Option { A, B, C, D, E, F, G, H, I, J }

    /** Lays out at the incoming max height like fastscroller's scrollbar, so an unbounded height throws. */
    private val strictRenderer =
        VerticalScrollbarRenderer { modifier, _ ->
            Layout(modifier = modifier.testTag("scrollbar")) { _, constraints ->
                check(constraints.hasBoundedHeight) { "Size(8 x ${constraints.maxHeight}) is out of range." }
                layout(8, constraints.maxHeight) {}
            }
        }

    @Test
    fun `opening a menu with a scrollbar renderer keeps intrinsic queries away from the scrollbar`() =
        runComposeUiTest {
            setContent {
                FormatDropdownField(
                    currentValue = null,
                    values = Option.entries.toImmutableList(),
                    onClick = {},
                    strings = DefaultStrings,
                    label = { Text("Field") },
                    scrollbarRenderer = strictRenderer,
                )
            }
            onNodeWithText("Field").performClick()
            waitForIdle()

            onNodeWithText("A").assertExists()
            onNodeWithTag("scrollbar").assertExists()
        }
}
