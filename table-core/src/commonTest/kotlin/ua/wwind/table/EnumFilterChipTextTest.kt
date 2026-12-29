package ua.wwind.table

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.collections.immutable.toImmutableList
import ua.wwind.table.filter.data.FilterConstraint
import ua.wwind.table.filter.data.TableFilterState
import ua.wwind.table.filter.data.TableFilterType
import ua.wwind.table.strings.DefaultStrings
import kotlin.test.Test

private enum class Fruit { Apple, Pear }

@OptIn(ExperimentalTestApi::class)
class EnumFilterChipTextTest {
    @Test
    fun `not equals enum filter has a chip text`() =
        runComposeUiTest {
            var text: String? = null
            setContent {
                text =
                    buildFilterChipTextUnsafe(
                        TableFilterType.EnumTableFilter(
                            options = Fruit.entries.toImmutableList(),
                            getTitle = { it.name },
                        ),
                        TableFilterState(FilterConstraint.NOT_EQUALS, listOf(Fruit.Pear)),
                        DefaultStrings,
                    )
            }
            waitForIdle()
            assertThat(text).isEqualTo("Not equals Pear")
        }
}
