package ua.wwind.table.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ScrollIndicatorTest {
    private val thumb = Color.Red

    /** A 100x100 px viewport over [contentHeight] px of white, scrolled to [scrollTo]. */
    private fun capture(
        contentHeight: Int,
        direction: LayoutDirection = LayoutDirection.Ltr,
        scrollTo: Int = 0,
    ): PixelMap {
        lateinit var result: PixelMap
        runComposeUiTest {
            lateinit var state: ScrollState
            setContent {
                CompositionLocalProvider(
                    LocalDensity provides Density(1f),
                    LocalLayoutDirection provides direction,
                ) {
                    state = rememberScrollState()
                    Column(
                        Modifier
                            .testTag("scroll")
                            .width(100.dp)
                            .heightIn(max = 100.dp)
                            .background(Color.White)
                            .verticalScrollIndicator(state, thumb)
                            .verticalScroll(state),
                    ) {
                        Spacer(Modifier.height(contentHeight.dp))
                    }
                }
            }
            if (scrollTo > 0) runBlocking { state.scrollTo(scrollTo) }
            waitForIdle()
            result = onNodeWithTag("scroll").captureToImage().toPixelMap()
        }
        return result
    }

    @Test
    fun `an overflowing content shows the thumb at the end edge, sized to the visible share`() {
        val pixels = capture(contentHeight = 400)
        // Thumb 4 px wide, 2 px from the end edge: x 94..97; 100 * 100 / 400 = 25 px long.
        assertThat(pixels[95, 1]).isEqualTo(thumb)
        assertThat(pixels[95, 23]).isEqualTo(thumb)
        assertThat(pixels[95, 30]).isEqualTo(Color.White)
        assertThat(pixels[50, 10]).isEqualTo(Color.White)
    }

    @Test
    fun `the thumb follows the scroll position`() {
        val pixels = capture(contentHeight = 400, scrollTo = 300)
        assertThat(pixels[95, 10]).isEqualTo(Color.White)
        assertThat(pixels[95, 98]).isEqualTo(thumb)
    }

    @Test
    fun `right to left puts the thumb at the left edge`() {
        val pixels = capture(contentHeight = 400, direction = LayoutDirection.Rtl)
        assertThat(pixels[4, 10]).isEqualTo(thumb)
        assertThat(pixels[95, 10]).isEqualTo(Color.White)
    }

    @Test
    fun `a content that fits shows no thumb`() {
        val pixels = capture(contentHeight = 80)
        assertThat(pixels[95, 10]).isEqualTo(Color.White)
    }
}
