package ua.wwind.table.strings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import kotlinx.datetime.LocalDate
import ua.wwind.table.filter.data.TableFilterNode

/**
 * Typed keys for all table UI strings.
 * Prefer extending this sealed class with objects per string key for exhaustiveness.
 */
public sealed class UiString {
    // Generic filter actions
    public object FilterClear : UiString()

    /** The active-filters chip that clears every filter. */
    public object FilterClearAll : UiString()

    public object FilterApply : UiString()

    // Placeholders
    public object FilterSearchPlaceholder : UiString()

    public object FilterEnterNumberPlaceholder : UiString()

    public object FilterSelectOnePlaceholder : UiString()

    public object FilterSelectManyPlaceholder : UiString()

    public object FilterRangeFromPlaceholder : UiString()

    public object FilterRangeToPlaceholder : UiString()

    public object FilterRangeIconDescription : UiString()

    public object FilterOptionsSearchPlaceholder : UiString()

    // Multi-select actions
    public object FilterSelectAll : UiString()

    public object FilterSelectNone : UiString()

    // Field labels
    public object FilterConditionLabel : UiString()

    public object FilterValueLabel : UiString()

    public object FilterDateLabel : UiString()

    // Inline input errors
    public object FilterErrorInvalidNumber : UiString()

    public object FilterErrorRangeIncomplete : UiString()

    public object FilterErrorRangeInverted : UiString()

    // Date picker
    public object DatePickerSelectDate : UiString()

    public object DatePickerConfirm : UiString()

    public object DatePickerCancel : UiString()

    public object DatePickerClear : UiString()

    /** Accessibility label of the date picker button that switches to typing the date. */
    public object DatePickerSwitchToTextInput : UiString()

    /** Accessibility label of the date picker button that switches back to the calendar. */
    public object DatePickerSwitchToCalendar : UiString()

    /** Error under a typed date that is not a real date. */
    public object DatePickerInvalidDate : UiString()

    /** Error under a typed date the field does not accept. */
    public object DatePickerDateNotAllowed : UiString()

    // Boolean titles
    public object BooleanTrueTitle : UiString()

    public object BooleanFalseTitle : UiString()

    public object BooleanAnyTitle : UiString()

    // Filter constraint titles
    public object FilterConstraintEquals : UiString()

    public object FilterConstraintNotEquals : UiString()

    public object FilterConstraintBetween : UiString()

    public object FilterConstraintContains : UiString()

    public object FilterConstraintIn : UiString()

    public object FilterConstraintStartsWith : UiString()

    public object FilterConstraintEndsWith : UiString()

    public object FilterConstraintNotIn : UiString()

    public object FilterConstraintInHierarchy : UiString()

    public object FilterConstraintGt : UiString()

    public object FilterConstraintGte : UiString()

    public object FilterConstraintLt : UiString()

    public object FilterConstraintLte : UiString()

    public object FilterConstraintIsNull : UiString()

    public object FilterConstraintIsNotNull : UiString()

    // Format
    public object FormatRules : UiString()

    public object FormatDesignTab : UiString()

    public object FormatConditionTab : UiString()

    public object FormatFieldTab : UiString()

    public object FormatVerticalAlignmentTop : UiString()

    public object FormatVerticalAlignmentCenter : UiString()

    public object FormatVerticalAlignmentBottom : UiString()

    public object FormatHorizontalAlignmentStart : UiString()

    public object FormatHorizontalAlignmentCenter : UiString()

    public object FormatHorizontalAlignmentEnd : UiString()

    public object FormatTextStyleNormal : UiString()

    public object FormatTextStyleBold : UiString()

    public object FormatTextStyleItalic : UiString()

    public object FormatTextStyleUnderline : UiString()

    public object FormatTextStyleStrikethrough : UiString()

    public object FormatLabelVerticalAlignment : UiString()

    public object FormatLabelHorizontalAlignment : UiString()

    public object FormatLabelTypography : UiString()

    public object FormatContentColor : UiString()

    public object FormatBackgroundColor : UiString()

    public object FormatChooseColor : UiString()

    public object FormatResetColor : UiString()

    /** Clears a format color field, which then shows no color. */
    public object FormatClearColor : UiString()

    public object FormatColorCancel : UiString()

    public object FormatColorConfirm : UiString()

    /** Label of the hex input in the color picker. */
    public object FormatColorHex : UiString()

    /** Shown under the hex input when it is not `#RRGGBB` or `#AARRGGBB`. */
    public object FormatColorHexInvalid : UiString()

    /** Shown in the color picker, next to the ratio, when text and background contrast is under 4.5:1. */
    public object FormatColorLowContrast : UiString()

    // Color picker swatches
    public object FormatColorDeepBlue : UiString()

    public object FormatColorSkyBlue : UiString()

    public object FormatColorEmeraldGreen : UiString()

    public object FormatColorLimeGreen : UiString()

    public object FormatColorSunsetOrange : UiString()

    public object FormatColorCherryRed : UiString()

    public object FormatColorPurpleHaze : UiString()

    public object FormatColorRosePink : UiString()

    public object FormatColorSteelGray : UiString()

    public object FormatColorGoldenAmber : UiString()

    public object FormatAlwaysApply : UiString()

    public object FormatDeleteRuleTitle : UiString()

    public object FormatDeleteRuleConfirm : UiString()

    public object FormatDeleteRuleCancel : UiString()

    /** Label of the button that adds a formatting rule. */
    public object FormatAddRule : UiString()

    /** Closes the formatting rules dialog. */
    public object FormatClose : UiString()

    /** Shown in place of the rule list when there are no rules. */
    public object FormatRulesEmpty : UiString()

    /** Leaves the rule editor without saving. */
    public object FormatRuleCancel : UiString()

    /** Saves the rule being edited. */
    public object FormatRuleSave : UiString()

    /** Opens the rule editor's menu with Duplicate and Delete. */
    public object FormatRuleMoreActions : UiString()

    /** Opens a copy of the edited rule in the editor. */
    public object FormatRuleDuplicate : UiString()

    /** Deletes the edited rule, after confirmation. */
    public object FormatRuleDelete : UiString()

    /** The drag handle of a rule; activating it opens Move up / Move down. */
    public object FormatRuleReorder : UiString()

    public object FormatRuleMoveUp : UiString()

    public object FormatRuleMoveDown : UiString()

    /** Clears the values of a condition's filter in the rule editor. */
    public object FormatRemoveCondition : UiString()

    /** Expands a condition in the rule editor. */
    public object FormatExpandCondition : UiString()

    /** Collapses a condition in the rule editor. */
    public object FormatCollapseCondition : UiString()

    /** Shown in the rule editor in place of a custom filter's editor. */
    public object FormatCustomFilterUnsupported : UiString()

    // Column header buttons

    /** Name of the header's sort button. */
    public object HeaderSort : UiString()

    /** State of a column sorted ascending. */
    public object HeaderSortedAscending : UiString()

    /** State of a column sorted descending. */
    public object HeaderSortedDescending : UiString()

    /** State of a sortable column that is not sorted. */
    public object HeaderNotSorted : UiString()

    /** Name of the header's filter button while the column has no active filter. */
    public object HeaderFilter : UiString()

    /** Name of the header's filter button while the column's filter is active. */
    public object HeaderFilterActive : UiString()

    /** The handle that drags a column to a new position. */
    public object HeaderDragColumn : UiString()

    // Active filter chips

    /** The arrow that scrolls the active-filter chips back. */
    public object FilterChipsScrollLeft : UiString()

    /** The arrow that scrolls the active-filter chips forward. */
    public object FilterChipsScrollRight : UiString()

    // Filter tree

    /** A group whose children are joined by OR: its operator switch and badge. */
    public object FilterOperatorAny : UiString()

    /** A group whose children are joined by AND: its operator switch and badge. */
    public object FilterOperatorAll : UiString()

    /** Follows the operator in a group line, as in "Any of these". */
    public object FilterOperatorOfThese : UiString()

    /** The tag and toggle of a negated group. */
    public object FilterNot : UiString()

    /**
     * Joins the values of a same-column OR group, as in "Status: Active or Pending", and the parts of an OR
     * group in a description.
     */
    public object FilterOr : UiString()

    /** Joins the parts of an AND group in a description. */
    public object FilterAnd : UiString()

    /** Leaves a condition's panel in the group popover and returns to the tree. */
    public object FilterBack : UiString()

    /** Describes a condition on a column the table does not know. */
    public object FilterUnknownField : UiString()

    /** Shown under the active filters while the filter has unresolved conditions and so is not applied. */
    public object FilterUnresolvedBlocked : UiString()

    // Grouping menu
    public object GroupBy : UiString()

    public object Ungroup : UiString()

    // Column menu
    public object ColumnMenuSortAscending : UiString()

    public object ColumnMenuSortDescending : UiString()

    public object ColumnMenuClearSort : UiString()

    public object ColumnMenuOpenFilter : UiString()

    public object ColumnMenuClearFilter : UiString()

    public object ColumnMenuPinLeft : UiString()

    public object ColumnMenuPinRight : UiString()

    public object ColumnMenuUnpin : UiString()

    public object ColumnMenuMoveLeft : UiString()

    public object ColumnMenuMoveRight : UiString()

    public object ColumnMenuAutoFit : UiString()

    public object ColumnMenuResetWidth : UiString()

    public object ColumnMenuHide : UiString()

    public object ColumnMenuShowHidden : UiString()

    public object ColumnMenuOptions : UiString()

    public object ColumnMenuReasonRowReorder : UiString()

    public object ColumnMenuReasonRowBlocks : UiString()

    public object ColumnMenuReasonFirst : UiString()

    public object ColumnMenuReasonLast : UiString()

    public object ColumnMenuReasonPinnedEdge : UiString()

    public object ColumnMenuReasonDefaultWidth : UiString()

    public object ColumnMenuReasonNothingToFit : UiString()

    public object ColumnMenuReasonLastVisible : UiString()

    public object ColumnMenuReasonLastUnpinned : UiString()

    // Tooltip actions
    public object TooltipDismiss : UiString()

    // Empty state
    public object EmptyNoData : UiString()

    public object EmptyNoResults : UiString()

    public object EmptyClearFilters : UiString()

    // Paged load states
    public object PagingLoading : UiString()

    public object PagingLoadError : UiString()

    public object PagingLoadMoreError : UiString()

    public object PagingRetry : UiString()
}

/**
 * Minimal string provider for table UI.
 */
@Stable
public interface StringProvider {
    @Composable
    public fun get(key: UiString): String

    /**
     * Date shown in date filter fields and active-filter chips; the date picker's text input mode takes a typed
     * date in the same field order and separators. Defaults to [defaultFormatDate].
     */
    @Composable
    public fun formatDate(date: LocalDate): String = defaultFormatDate(date)

    /** Number shown in active-filter chips. Defaults to [defaultFormatNumber]. */
    @Composable
    public fun formatNumber(value: Number): String = defaultFormatNumber(value)

    /** Accessibility label of the × that removes one condition, e.g. `"Remove filter Qty"`. */
    @Composable
    public fun removeFilterLabel(subject: String): String = "Remove filter $subject"

    /** An unresolved condition read as part of a group's description, e.g. `"Unknown field: legacyCode"`. */
    @Composable
    public fun unresolvedFilterDescription(title: String): String = "Unknown field: $title"

    /** Accessibility label of the × that removes a group, e.g. `"Remove group Type, Qty, Vip"`. */
    @Composable
    public fun removeFilterGroupLabel(columns: String): String = "Remove group $columns"

    /** A group chip's operator badge with its number of active children, e.g. `"Any 3"`. */
    @Composable
    public fun filterOperatorBadge(
        operator: TableFilterNode.Operator,
        count: Int,
    ): String {
        val word =
            when (operator) {
                TableFilterNode.Operator.OR -> get(UiString.FilterOperatorAny)
                TableFilterNode.Operator.AND -> get(UiString.FilterOperatorAll)
            }
        return "$word $count"
    }

    /**
     * A condition read as part of a group's description, from its column [title] and its chip [text], e.g.
     * `"Qty equals 5"`. The default lowers the first letter of [text], which starts with the constraint.
     */
    @Composable
    public fun filterConditionDescription(
        title: String,
        text: String,
    ): String = "$title ${text.replaceFirstChar(Char::lowercaseChar)}"

    /**
     * A group read as one sentence for accessibility, from the already described [parts] of its children:
     * `"Any of: A, or B"` for [TableFilterNode.Operator.OR], `"All of: A and B"` for
     * [TableFilterNode.Operator.AND], led by `"Not "` when [negated].
     */
    @Composable
    public fun filterGroupDescription(
        operator: TableFilterNode.Operator,
        negated: Boolean,
        parts: List<String>,
    ): String {
        val sentence =
            when (operator) {
                TableFilterNode.Operator.OR -> "any of: " + parts.joinToString(", ${get(UiString.FilterOr)} ")
                TableFilterNode.Operator.AND -> "all of: " + parts.joinToString(" ${get(UiString.FilterAnd)} ")
            }
        return if (negated) "Not $sentence" else sentence.replaceFirstChar(Char::uppercaseChar)
    }
}

/**
 * Default English strings for the table UI.
 */
public object DefaultStrings : StringProvider {
    /**
     * One exhaustive arm per [UiString] key, each a string literal. The arms do not interact, so
     * the complexity count is the number of strings the table has rather than branching a reader
     * has to follow — `CyclomaticComplexMethod` is suppressed rather than fixed. Splitting the
     * table by category would only hide which keys are covered from the compiler.
     */
    @Suppress("CyclomaticComplexMethod")
    @Composable
    public override fun get(key: UiString): String =
        when (key) {
            // Generic
            UiString.FilterClear -> "Clear"

            UiString.FilterClearAll -> "Clear all"

            UiString.FilterApply -> "Apply"

            // Placeholders
            UiString.FilterSearchPlaceholder -> "Search..."

            UiString.FilterEnterNumberPlaceholder -> "Enter number..."

            UiString.FilterSelectOnePlaceholder -> "Select one"

            UiString.FilterSelectManyPlaceholder -> "Select many"

            UiString.FilterRangeFromPlaceholder -> "From"

            UiString.FilterRangeToPlaceholder -> "To"

            UiString.FilterRangeIconDescription -> "Range"

            UiString.FilterOptionsSearchPlaceholder -> "Search options…"

            // Multi-select actions
            UiString.FilterSelectAll -> "Select all"

            UiString.FilterSelectNone -> "None"

            // Field labels
            UiString.FilterConditionLabel -> "Condition"

            UiString.FilterValueLabel -> "Value"

            UiString.FilterDateLabel -> "Date"

            // Inline input errors
            UiString.FilterErrorInvalidNumber -> "Enter a valid number"

            UiString.FilterErrorRangeIncomplete -> "Enter both values"

            UiString.FilterErrorRangeInverted -> "From must not be greater than To"

            // Date picker
            UiString.DatePickerSelectDate -> "Select date"

            UiString.DatePickerConfirm -> "Confirm"

            UiString.DatePickerCancel -> "Cancel"

            UiString.DatePickerClear -> "Clear"

            UiString.DatePickerSwitchToTextInput -> "Switch to text input mode"

            UiString.DatePickerSwitchToCalendar -> "Switch to calendar input mode"

            UiString.DatePickerInvalidDate -> "Enter a valid date"

            UiString.DatePickerDateNotAllowed -> "Date not allowed"

            // Boolean
            UiString.BooleanTrueTitle -> "Yes"

            UiString.BooleanFalseTitle -> "No"

            UiString.BooleanAnyTitle -> "Any"

            // Constraints
            UiString.FilterConstraintEquals -> "Equals"

            UiString.FilterConstraintNotEquals -> "Not equals"

            UiString.FilterConstraintBetween -> "Between"

            UiString.FilterConstraintContains -> "Contains"

            UiString.FilterConstraintIn -> "Is any of"

            UiString.FilterConstraintStartsWith -> "Starts with"

            UiString.FilterConstraintEndsWith -> "Ends with"

            UiString.FilterConstraintNotIn -> "Is none of"

            UiString.FilterConstraintInHierarchy -> "In group"

            UiString.FilterConstraintGt -> "Greater than"

            UiString.FilterConstraintGte -> "Greater than or equal"

            UiString.FilterConstraintLt -> "Less than"

            UiString.FilterConstraintLte -> "Less than or equal"

            UiString.FilterConstraintIsNull -> "Is empty"

            UiString.FilterConstraintIsNotNull -> "Is not empty"

            // Format
            UiString.FormatRules -> "Formatting rules"

            UiString.FormatDesignTab -> "Design"

            UiString.FormatConditionTab -> "Condition"

            UiString.FormatFieldTab -> "Fields"

            UiString.FormatVerticalAlignmentTop -> "Top"

            UiString.FormatVerticalAlignmentCenter -> "Center"

            UiString.FormatVerticalAlignmentBottom -> "Bottom"

            UiString.FormatHorizontalAlignmentStart -> "Start"

            UiString.FormatHorizontalAlignmentCenter -> "Center"

            UiString.FormatHorizontalAlignmentEnd -> "End"

            UiString.FormatLabelVerticalAlignment -> "Vertical alignment"

            UiString.FormatLabelHorizontalAlignment -> "Horizontal alignment"

            UiString.FormatLabelTypography -> "Text style"

            UiString.FormatTextStyleNormal -> "Normal"

            UiString.FormatTextStyleItalic -> "Italic"

            UiString.FormatTextStyleBold -> "Bold"

            UiString.FormatTextStyleUnderline -> "Underline"

            UiString.FormatTextStyleStrikethrough -> "Strikethrough"

            UiString.FormatContentColor -> "Content color"

            UiString.FormatBackgroundColor -> "Background color"

            UiString.FormatChooseColor -> "Choose color"

            UiString.FormatResetColor -> "Reset color"

            UiString.FormatClearColor -> "Clear color"

            UiString.FormatColorCancel -> "Cancel"

            UiString.FormatColorConfirm -> "OK"

            UiString.FormatColorHex -> "Hex"

            UiString.FormatColorHexInvalid -> "Use #RRGGBB or #AARRGGBB"

            UiString.FormatColorLowContrast -> "Low contrast. Aim for at least 4.5:1"

            UiString.FormatColorDeepBlue -> "Deep blue"

            UiString.FormatColorSkyBlue -> "Sky blue"

            UiString.FormatColorEmeraldGreen -> "Emerald green"

            UiString.FormatColorLimeGreen -> "Lime green"

            UiString.FormatColorSunsetOrange -> "Sunset orange"

            UiString.FormatColorCherryRed -> "Cherry red"

            UiString.FormatColorPurpleHaze -> "Purple haze"

            UiString.FormatColorRosePink -> "Rose pink"

            UiString.FormatColorSteelGray -> "Steel gray"

            UiString.FormatColorGoldenAmber -> "Golden amber"

            UiString.FormatAlwaysApply -> "Always"

            UiString.FormatDeleteRuleTitle -> "Delete this rule?"

            UiString.FormatDeleteRuleConfirm -> "Delete"

            UiString.FormatDeleteRuleCancel -> "Cancel"

            UiString.FormatAddRule -> "Add rule"

            UiString.FormatClose -> "Close"

            UiString.FormatRulesEmpty -> "No rules yet. Add a rule to highlight rows or cells."

            UiString.FormatRuleCancel -> "Cancel"

            UiString.FormatRuleSave -> "Save"

            UiString.FormatRuleMoreActions -> "More actions"

            UiString.FormatRuleDuplicate -> "Duplicate"

            UiString.FormatRuleDelete -> "Delete"

            UiString.FormatRuleReorder -> "Reorder"

            UiString.FormatRuleMoveUp -> "Move up"

            UiString.FormatRuleMoveDown -> "Move down"

            UiString.FormatRemoveCondition -> "Remove filter"

            UiString.FormatExpandCondition -> "Expand"

            UiString.FormatCollapseCondition -> "Collapse"

            UiString.FormatCustomFilterUnsupported -> "Custom filters are not supported in conditional formatting"

            // Column header buttons
            UiString.HeaderSort -> "Sort"

            UiString.HeaderSortedAscending -> "Sorted ascending"

            UiString.HeaderSortedDescending -> "Sorted descending"

            UiString.HeaderNotSorted -> "Not sorted"

            UiString.HeaderFilter -> "Filter"

            UiString.HeaderFilterActive -> "Filter (active)"

            UiString.HeaderDragColumn -> "Drag column"

            // Active filter chips
            UiString.FilterChipsScrollLeft -> "Scroll left"

            UiString.FilterChipsScrollRight -> "Scroll right"

            // Filter tree
            UiString.FilterOperatorAny -> "Any"

            UiString.FilterOperatorAll -> "All"

            UiString.FilterOperatorOfThese -> "of these"

            UiString.FilterNot -> "NOT"

            UiString.FilterOr -> "or"

            UiString.FilterAnd -> "and"

            UiString.FilterBack -> "Back"

            UiString.FilterUnknownField -> "Unknown field"

            UiString.FilterUnresolvedBlocked -> "Filter contains unknown fields — remove them to apply"

            // Grouping menu
            UiString.GroupBy -> "Group by"

            UiString.Ungroup -> "Ungroup"

            // Column menu
            UiString.ColumnMenuSortAscending -> "Sort ascending"

            UiString.ColumnMenuSortDescending -> "Sort descending"

            UiString.ColumnMenuClearSort -> "Clear sort"

            UiString.ColumnMenuOpenFilter -> "Filter…"

            UiString.ColumnMenuClearFilter -> "Clear filter"

            UiString.ColumnMenuPinLeft -> "Pin left"

            UiString.ColumnMenuPinRight -> "Pin right"

            UiString.ColumnMenuUnpin -> "Unpin"

            UiString.ColumnMenuMoveLeft -> "Move left"

            UiString.ColumnMenuMoveRight -> "Move right"

            UiString.ColumnMenuAutoFit -> "Auto-fit width"

            UiString.ColumnMenuResetWidth -> "Reset width"

            UiString.ColumnMenuHide -> "Hide column"

            UiString.ColumnMenuShowHidden -> "Show hidden columns"

            UiString.ColumnMenuOptions -> "Column options"

            UiString.ColumnMenuReasonRowReorder -> "Unavailable while rows can be reordered"

            UiString.ColumnMenuReasonRowBlocks -> "Unavailable while row blocks are shown"

            UiString.ColumnMenuReasonFirst -> "Already first"

            UiString.ColumnMenuReasonLast -> "Already last"

            UiString.ColumnMenuReasonPinnedEdge -> "Already at the pinned edge"

            UiString.ColumnMenuReasonDefaultWidth -> "Already at default width"

            UiString.ColumnMenuReasonNothingToFit -> "No content to fit yet"

            UiString.ColumnMenuReasonLastVisible -> "The last visible column can't be hidden"

            UiString.ColumnMenuReasonLastUnpinned -> "At least one column must stay unpinned"

            // Tooltip actions
            UiString.TooltipDismiss -> "Dismiss"

            // Empty state
            UiString.EmptyNoData -> "No data"

            UiString.EmptyNoResults -> "No results match the current filters"

            UiString.EmptyClearFilters -> "Clear filters"

            // Paged load states
            UiString.PagingLoading -> "Loading"

            UiString.PagingLoadError -> "Couldn't load data"

            UiString.PagingLoadMoreError -> "Couldn't load some rows"

            UiString.PagingRetry -> "Retry"
        }
}
