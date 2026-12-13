package ua.wwind.table.interaction

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableSettings
import ua.wwind.table.state.TableState
import ua.wwind.table.state.buildRowUnitIndex
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class EstimatedUnitHeightTest {
    @Test
    fun `a collapsed block estimates one row for its header band`() =
        runComposeUiTest {
            lateinit var state: TableState<String>
            setContent {
                state =
                    rememberTableState(
                        columns = persistentListOf("a"),
                        settings = TableSettings(showRowDividers = false),
                        dimensions = TableDefaults.compactDimensions(),
                    )
            }
            waitForIdle()
            runOnIdle {
                state.rowUnits = buildRowUnitIndex(5, listOf(1..3))
                state.rowHidden = { it in 1..3 }
                val density = Density(1f)
                val rowPx =
                    state.effectiveDimensions.rowHeight.value
                        .toInt()

                assertThat(state.estimatedUnitHeight(1, density)).isEqualTo(rowPx)
                assertThat(state.estimatedUnitHeight(0, density)).isEqualTo(rowPx)
            }
        }
}
