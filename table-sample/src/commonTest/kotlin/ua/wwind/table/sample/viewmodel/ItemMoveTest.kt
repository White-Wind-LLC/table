package ua.wwind.table.sample.viewmodel

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

class ItemMoveTest {
    private val rows = listOf("a", "b", "c", "d")

    @Test
    fun `a row moved to the end shifts the rows in between`() {
        assertThat(rows.withItemMoved(from = 0, to = 3)).isEqualTo(listOf("b", "c", "d", "a"))
    }

    @Test
    fun `a row moved to the start shifts the rows in between`() {
        assertThat(rows.withItemMoved(from = 3, to = 0)).isEqualTo(listOf("d", "a", "b", "c"))
    }
}
