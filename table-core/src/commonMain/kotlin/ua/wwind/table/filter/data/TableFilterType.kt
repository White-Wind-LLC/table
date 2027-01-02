package ua.wwind.table.filter.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

/**
 * Describes the UI and behavior of a column filter for values of type [T].
 * Each subtype enumerates supported [constraints] and, when needed, parsing/formatting helpers.
 */
@Immutable
public sealed class TableFilterType<T>(
    public open val constraints: ImmutableList<FilterConstraint>,
) {
    /** Text filter supporting contains/starts/ends/equals constraints. */
    @Immutable
    public data class TextTableFilter(
        override val constraints: ImmutableList<FilterConstraint> =
            persistentListOf(
                FilterConstraint.CONTAINS,
                FilterConstraint.STARTS_WITH,
                FilterConstraint.ENDS_WITH,
                FilterConstraint.EQUALS,
            ),
    ) : TableFilterType<String>(constraints)

    /** Numeric filter with optional range slider support via [rangeOptions] and [delegate]. */
    @Immutable
    public data class NumberTableFilter<T : Number>(
        override val constraints: ImmutableList<FilterConstraint> =
            persistentListOf(
                FilterConstraint.GT,
                FilterConstraint.GTE,
                FilterConstraint.LT,
                FilterConstraint.LTE,
                FilterConstraint.EQUALS,
                FilterConstraint.NOT_EQUALS,
                FilterConstraint.BETWEEN,
            ),
        val delegate: NumberFilterDelegate<T>,
        val rangeOptions: Pair<T, T>? = null,
    ) : TableFilterType<T>(constraints) {
        /** Parsing/formatting and comparison helpers for numeric types. */
        public interface NumberFilterDelegate<T : Number> {
            public val regex: Regex
            public val default: T

            /**
             * Software keyboard for the filter's number fields. Defaults to [KeyboardType.Decimal].
             * The iOS number pads have no minus key, so negative values can't be typed there.
             */
            public val keyboardType: KeyboardType get() = KeyboardType.Decimal

            public fun parse(input: String): T?

            public fun format(value: T): String

            public fun toSliderValue(value: T): Float

            public fun fromSliderValue(value: Float): T

            public fun compare(
                a: T,
                b: T,
            ): Boolean
        }

        /** Default helpers for Int values. */
        public object IntDelegate : NumberFilterDelegate<Int> {
            public override val regex: Regex = Regex("^-?\\d*$")
            public override val default: Int = 0
            public override val keyboardType: KeyboardType = KeyboardType.Number

            public override fun parse(input: String): Int? = input.toIntOrNull()

            public override fun format(value: Int): String = value.toString()

            public override fun toSliderValue(value: Int): Float = value.toFloat()

            public override fun fromSliderValue(value: Float): Int = value.roundToInt()

            public override fun compare(
                a: Int,
                b: Int,
            ): Boolean = a <= b
        }

        /** Default helpers for Double values. */
        public object DoubleDelegate : NumberFilterDelegate<Double> {
            public override val regex: Regex = Regex("""^-?\d*\.?\d*$""")
            public override val default: Double = 0.0

            public override fun parse(input: String): Double? = input.toDoubleOrNull()

            public override fun format(value: Double): String = value.toString()

            public override fun toSliderValue(value: Double): Float = value.toFloat()

            public override fun fromSliderValue(value: Float): Double = value.toDouble()

            public override fun compare(
                a: Double,
                b: Double,
            ): Boolean = a <= b
        }
    }

    /** Boolean filter with a single EQUALS constraint. */
    @Immutable
    public data class BooleanTableFilter(
        override val constraints: ImmutableList<FilterConstraint> =
            persistentListOf(
                FilterConstraint.EQUALS,
            ),
        val getTitle: @Composable ((BooleanType) -> String)? = null,
    ) : TableFilterType<Boolean>(constraints)

    /** Date filter with comparison and equals constraints. */
    @Immutable
    public data class DateTableFilter(
        override val constraints: ImmutableList<FilterConstraint> =
            persistentListOf(
                FilterConstraint.GT,
                FilterConstraint.GTE,
                FilterConstraint.LT,
                FilterConstraint.LTE,
                FilterConstraint.EQUALS,
                FilterConstraint.BETWEEN,
            ),
    ) : TableFilterType<LocalDate>(constraints)

    /** Disabled filter type used when filtering must be explicitly turned off for a column. */
    @Immutable
    public data object DisabledTableFilter : TableFilterType<Nothing>(
        constraints = persistentListOf(),
    )

    /**
     * Enum filter supporting IN/NOT_IN/EQUALS with custom [getTitle] provider.
     *
     * @param getHint an optional one-line explanation shown under an option's title in the options list; null for an
     *   option without one. Selected values, placeholders and chips show the title only. It precedes [getTitle] so that
     *   [getTitle] stays the trailing lambda.
     */
    @Immutable
    public data class EnumTableFilter<T : Enum<T>>(
        val options: ImmutableList<T>,
        override val constraints: ImmutableList<FilterConstraint> =
            persistentListOf(
                FilterConstraint.IN,
                FilterConstraint.NOT_IN,
                FilterConstraint.EQUALS,
            ),
        val getHint: (@Composable (T) -> String?)? = null,
        val getTitle: @Composable (T) -> String,
    ) : TableFilterType<ImmutableList<T>>(constraints)

    /**
     * Custom filter type that delegates UI rendering and state logic to user-provided implementations.
     * Allows full control over filter UI while maintaining visual consistency with built-in filters.
     *
     * @param T the type of filter state managed by the custom filter
     * @param E the type of table data accessible in filter rendering
     * @param renderFilter provides UI rendering callbacks for main panel and fast filter
     * @param stateProvider provides state introspection callbacks for active state detection and chip text
     */
    @Immutable
    public data class CustomTableFilter<T, E>(
        val renderFilter: CustomFilterRenderer<T, E>,
        val stateProvider: CustomFilterStateProvider<T>,
    ) : TableFilterType<T>(constraints = persistentListOf())

    /**
     * Actions interface for custom filters to control apply/clear behavior.
     * Custom filters publish this from [CustomFilterRenderer.RenderPanel] through
     * [CustomFilterPanelActions] to enable FilterPanelActions integration.
     */
    public interface CustomFilterActions {
        /**
         * Apply the current filter state. Called when user clicks Apply button (manual mode).
         */
        public fun applyFilter()

        /**
         * Clear the filter state. Called when user clicks Clear button.
         */
        public fun clearFilter()
    }
}

/**
 * Handle a custom filter panel publishes its apply/clear behavior into.
 *
 * The panel calls [set] during composition; the host reads it back from the Apply/Clear buttons
 * after composition. A panel that never calls [set] leaves the buttons as no-ops. Instances are
 * created by the library and handed to [CustomFilterRenderer.RenderPanel] — implementers only ever
 * receive one.
 */
@Stable
public class CustomFilterPanelActions internal constructor() {
    internal var actions: TableFilterType.CustomFilterActions? = null

    /** Publish the [actions] the host's Apply/Clear buttons should drive. */
    public fun set(actions: TableFilterType.CustomFilterActions) {
        this.actions = actions
    }
}

/**
 * Interface for rendering custom filter UI in different contexts.
 * Implementations control the complete visual appearance and interaction logic.
 *
 * @param T the type of filter state
 * @param E the type of table data accessible during rendering
 */
public interface CustomFilterRenderer<T, E> {
    /**
     * Render the main filter panel shown in a dropdown when the filter button is clicked.
     *
     * @param currentState the current filter state from the table
     * @param tableData the current table data for accessing context like displayed items
     * @param panelActions handle to publish apply/clear behavior into via
     *   [CustomFilterPanelActions.set]; leaving it untouched makes the host's Apply/Clear buttons
     *   no-ops
     * @param onDismiss callback to close the filter panel
     * @param onChange callback to update the filter state; pass null to clear the filter
     */
    @Composable
    public fun RenderPanel(
        currentState: TableFilterState<T>?,
        tableData: E,
        panelActions: CustomFilterPanelActions,
        onDismiss: () -> Unit,
        onChange: (TableFilterState<T>?) -> Unit,
    )

    /**
     * Render the fast filter shown inline in the fast filters row.
     * Return null or empty composable if fast filter is not supported.
     *
     * @param currentState the current filter state from the table
     * @param tableData the current table data for accessing context like displayed items
     * @param onChange callback to update the filter state; pass null to clear the filter
     */
    @Composable
    public fun RenderFastFilter(
        currentState: TableFilterState<T>?,
        tableData: E,
        onChange: (TableFilterState<T>?) -> Unit,
    )
}

/**
 * Interface for providing custom filter state introspection.
 * Used by the table to determine visual states and generate user-facing text.
 *
 * @param T the type of filter state
 */
public interface CustomFilterStateProvider<T> {
    /**
     * Build user-facing text to display in the active filters chip.
     * Return null to prevent the chip from being shown.
     *
     * @param state the current filter state from the table
     * @return chip text or null
     */
    @Composable
    public fun buildChipText(state: TableFilterState<T>?): String?
}
