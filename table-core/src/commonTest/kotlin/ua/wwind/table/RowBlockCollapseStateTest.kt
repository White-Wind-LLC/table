package ua.wwind.table

import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEmpty
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import kotlin.test.Test

class RowBlockCollapseStateTest {
    @Test
    fun `a new state collapses nothing`() {
        val state = RowBlockCollapseState()
        assertThat(state.isCollapsed("a")).isFalse()
        assertThat(state.collapsedIds).isEmpty()
    }

    @Test
    fun `initially collapsed ids start collapsed`() {
        val state = RowBlockCollapseState(initiallyCollapsed = setOf("a", "b"))
        assertThat(state.isCollapsed("a")).isTrue()
        assertThat(state.isCollapsed("b")).isTrue()
        assertThat(state.isCollapsed("c")).isFalse()
    }

    @Test
    fun `toggle flips one block`() {
        val state = RowBlockCollapseState()
        state.toggle("a")
        assertThat(state.isCollapsed("a")).isTrue()
        state.toggle("a")
        assertThat(state.isCollapsed("a")).isFalse()
    }

    @Test
    fun `setCollapsed is idempotent`() {
        val state = RowBlockCollapseState()
        state.setCollapsed("a", true)
        state.setCollapsed("a", true)
        assertThat(state.isCollapsed("a")).isTrue()
        state.setCollapsed("a", false)
        state.setCollapsed("a", false)
        assertThat(state.isCollapsed("a")).isFalse()
    }

    @Test
    fun `collapseAll adds to the collapsed blocks and expandAll clears them`() {
        val state = RowBlockCollapseState(initiallyCollapsed = setOf("x"))
        state.collapseAll(listOf("a", "b"))
        assertThat(state.collapsedIds).containsExactlyInAnyOrder("x", "a", "b")
        state.expandAll()
        assertThat(state.collapsedIds).isEmpty()
    }

    @Test
    fun `collapsedIds is a copy that later changes leave alone`() {
        val state = RowBlockCollapseState(initiallyCollapsed = setOf("a"))
        val before = state.collapsedIds
        state.toggle("b")
        assertThat(before).containsExactlyInAnyOrder("a")
    }
}
