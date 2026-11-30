package ua.wwind.table.platform

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlin.test.Test

class DateInputFormatTest {
    private fun inputFormatOf(format: (LocalDate) -> String): DateInputFormat? =
        DateInputFormat.of(format(DateInputFormat.SAMPLE))

    private val dotted = inputFormatOf { "${it.day.pad()}.${it.month.number.pad()}.${it.year}" }!!

    @Test
    fun `the pattern follows the shown date and not the locale`() {
        assertThat(dotted.placeholder).isEqualTo("DD.MM.YYYY")
        assertThat(inputFormatOf { "${it.year}-${it.month.number.pad()}-${it.day.pad()}" }!!.placeholder)
            .isEqualTo("YYYY-MM-DD")
        assertThat(inputFormatOf { "${it.month.number.pad()}/${it.day.pad()}/${it.year}" }!!.placeholder)
            .isEqualTo("MM/DD/YYYY")
    }

    @Test
    fun `literal text around the fields is kept`() {
        val japanese = inputFormatOf { "${it.year}年${it.month.number.pad()}月${it.day.pad()}日" }!!

        assertThat(japanese.placeholder).isEqualTo("YYYY年MM月DD日")
        assertThat(japanese.display("20261201")).isEqualTo("2026年12月01日")
    }

    @Test
    fun `a shown date without all three numeric fields gives no input format`() {
        assertThat(inputFormatOf { "${it.day} ${it.month.name} ${it.year}" }).isNull()
        assertThat(inputFormatOf { "${it.day.pad()}.${it.month.number.pad()}.${it.year % 100}" }).isNull()
    }

    @Test
    fun `digits are read in the field order of the pattern`() {
        assertThat(dotted.parse("01122026")).isEqualTo(LocalDate(2026, 12, 1))
        assertThat(dotted.digitsOf(LocalDate(2026, 12, 1))).isEqualTo("01122026")
    }

    @Test
    fun `incomplete or impossible dates do not parse`() {
        assertThat(dotted.parse("0112202")).isNull()
        assertThat(dotted.parse("31022026")).isNull()
        assertThat(dotted.parse("00012026")).isNull()
    }

    @Test
    fun `separators appear once the digits after them are typed`() {
        assertThat(dotted.display("")).isEqualTo("")
        assertThat(dotted.display("01")).isEqualTo("01")
        assertThat(dotted.display("011")).isEqualTo("01.1")
        assertThat(dotted.display("01122026")).isEqualTo("01.12.2026")
    }

    @Test
    fun `cursor offsets skip the separators`() {
        // "01.1": digit offsets 0..3 map to 0, 1, 3, 4 in the shown text.
        assertThat((0..3).map { dotted.displayOffset("011", it) }).isEqualTo(listOf(0, 1, 3, 4))
        assertThat((0..4).map { dotted.digitOffset("011", it) }).isEqualTo(listOf(0, 1, 2, 2, 3))
    }

    private fun Int.pad(): String = toString().padStart(2, '0')
}
