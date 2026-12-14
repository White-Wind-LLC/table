package ua.wwind.table.sample.docs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.painterResource
import ua.wwind.table.ColumnSpec
import ua.wwind.table.RowBlocks
import ua.wwind.table.Table
import ua.wwind.table.config.RowHeightMode
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableSettings
import ua.wwind.table.data.SortOrder
import ua.wwind.table.filter.data.FilterConstraint
import ua.wwind.table.filter.data.TableFilterState
import ua.wwind.table.filter.data.TableFilterType
import ua.wwind.table.icon.TableIcons
import ua.wwind.table.isBlockCollapsed
import ua.wwind.table.rememberRowBlockCollapseState
import ua.wwind.table.sample.icon.SampleIcons
import ua.wwind.table.state.rememberTableState
import ua.wwind.table.tableColumns

private val CellPadding = 12.dp
private const val MAX_STOCK = 150f
private val AvatarColors =
    listOf(Color(0xFF6750A4), Color(0xFF006A6A), Color(0xFFB3261E), Color(0xFF7D5260), Color(0xFF386A20))
private val RatingStar = Color(0xFFF4B400)
private val LowStockBar = Color(0xFFE6A23C)

/**
 * The README image: a window card over a gradient backdrop holding a [Table] that shows off rich
 * cells, filter chips, sorting, pinned columns on both sides, checkbox selection, collapsible row
 * blocks and a footer. Rendered by [ReadmeScreenshotsTest].
 */
@Composable
internal fun ReadmeShowcase(dark: Boolean) {
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        ShowcaseWindow(dark = dark, title = "Inventory") { ShowcaseTable() }
    }
}

@Composable
private fun ShowcaseWindow(
    dark: Boolean,
    title: String,
    content: @Composable () -> Unit,
) {
    val backdrop =
        if (dark) {
            Brush.linearGradient(listOf(Color(0xFF1A1530), Color(0xFF0F2A2E)))
        } else {
            Brush.linearGradient(listOf(Color(0xFFE9E3FF), Color(0xFFD9F2EF)))
        }
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.fillMaxSize().background(backdrop).padding(32.dp)) {
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize().shadow(24.dp, shape),
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    listOf(Color(0xFFFF5F57), Color(0xFFFEBC2E), Color(0xFF28C840)).forEach {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(it))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                Box(Modifier.padding(12.dp)) { content() }
            }
        }
    }
}

@Composable
private fun ShowcaseTable() {
    val rows = showcaseRows
    val tableData = remember { ShowcaseTableData(rows, showcaseSelectedIds) }
    val columns = remember { showcaseColumns() }
    val state =
        rememberTableState(
            columns = ShowcaseColumn.entries.toImmutableList(),
            settings =
                TableSettings(
                    showActiveFiltersHeader = true,
                    rowHeightMode = RowHeightMode.Dynamic,
                    pinnedStartCount = 2,
                    pinnedEndCount = 1,
                    showFooter = true,
                    showVerticalDividers = false,
                ),
            dimensions = TableDefaults.standardDimensions().copy(rowHeight = 48.dp),
        )
    // The rows are filtered and sorted up front; this only puts the chips and the sort arrow on screen.
    LaunchedEffect(state) {
        state.setSort(ShowcaseColumn.Revenue, SortOrder.DESCENDING)
        state.setFilter(ShowcaseColumn.Rating, TableFilterState(FilterConstraint.GTE, listOf(SHOWCASE_MIN_RATING)))
        state.setFilter(
            ShowcaseColumn.Price,
            TableFilterState(FilterConstraint.BETWEEN, listOf(SHOWCASE_MIN_PRICE, SHOWCASE_MAX_PRICE)),
        )
    }
    val collapse = rememberRowBlockCollapseState(initiallyCollapsed = setOf(ShowcaseCategory.Outdoor))
    val blocks =
        remember {
            RowBlocks<ShowcaseProduct>(
                blockOf = { it.category },
                collapse = collapse,
                blockHeader = { blockId, _ ->
                    CategoryHeader(blockId as ShowcaseCategory, rows, collapsed = isBlockCollapsed)
                },
            )
        }
    Table(
        itemsCount = rows.size,
        itemAt = { rows.getOrNull(it) },
        state = state,
        columns = columns,
        tableData = tableData,
        rowKey = { product, index -> product?.id ?: "_$index" },
        rowBlocks = blocks,
    )
}

@Suppress("LongMethod")
private fun showcaseColumns(): ImmutableList<ColumnSpec<ShowcaseProduct, ShowcaseColumn, ShowcaseTableData>> =
    tableColumns {
        column(ShowcaseColumn.Check, valueOf = { it.id }) {
            width(52.dp, 52.dp)
            resizable(false)
            header { data -> SelectAllCheckbox(data) }
            cell { product, data ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Checkbox(checked = product.id in data.selectedIds, onCheckedChange = {})
                }
            }
        }
        column(ShowcaseColumn.Product, valueOf = { it.name }) {
            header("Product")
            width(240.dp, 270.dp)
            sortable()
            filter(TableFilterType.TextTableFilter())
            cell { product, _ -> ProductCell(product) }
            footer { data ->
                Text(
                    "${data.rows.size} products · ${data.selectedIds.size} selected",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = CellPadding),
                )
            }
        }
        column(ShowcaseColumn.Status, valueOf = { it.status }) {
            header("Status")
            width(140.dp, 150.dp)
            filter(TableFilterType.EnumTableFilter(ShowcaseStatus.entries.toImmutableList()) { it.title })
            cell { product, _ -> Box(Modifier.padding(horizontal = CellPadding)) { StatusChip(product.status) } }
        }
        column(ShowcaseColumn.Stock, valueOf = { it.stock }) {
            header("Stock")
            width(130.dp, 140.dp)
            sortable()
            cell { product, _ -> StockCell(product.stock) }
        }
        column(ShowcaseColumn.Price, valueOf = { it.price }) {
            header("Price")
            width(110.dp, 116.dp)
            numeric()
            sortable()
            filter(TableFilterType.NumberTableFilter(delegate = TableFilterType.NumberTableFilter.DoubleDelegate))
            cell { product, _ -> Text(money(product.price), Modifier.padding(horizontal = CellPadding)) }
        }
        column(ShowcaseColumn.Sold, valueOf = { it.sold }) {
            header("Sold")
            width(90.dp, 100.dp)
            numeric()
            sortable()
            cell { product, _ -> Text(product.sold.toString(), Modifier.padding(horizontal = CellPadding)) }
        }
        column(ShowcaseColumn.Rating, valueOf = { it.rating }) {
            header("Rating")
            width(124.dp, 128.dp)
            sortable()
            filter(TableFilterType.NumberTableFilter(delegate = TableFilterType.NumberTableFilter.DoubleDelegate))
            cell { product, _ -> RatingCell(product.rating) }
        }
        column(ShowcaseColumn.Trend, valueOf = { it.trend.last() }) {
            header("7-day trend")
            width(120.dp, 120.dp)
            cell { product, _ -> Box(Modifier.padding(horizontal = CellPadding)) { Sparkline(product.trend) } }
        }
        column(ShowcaseColumn.Revenue, valueOf = { it.revenue }) {
            header("Revenue")
            width(120.dp, 130.dp)
            numeric()
            sortable()
            cell { product, _ ->
                Text(
                    money(product.revenue),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = CellPadding),
                )
            }
            footer { data ->
                Text(
                    money(data.rows.sumOf { it.revenue }),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = CellPadding),
                )
            }
        }
    }

@Composable
private fun SelectAllCheckbox(data: ShowcaseTableData) {
    val checked = data.rows.count { it.id in data.selectedIds }
    val state =
        when (checked) {
            0 -> ToggleableState.Off
            data.rows.size -> ToggleableState.On
            else -> ToggleableState.Indeterminate
        }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        TriStateCheckbox(state = state, onClick = {})
    }
}

@Composable
private fun ProductCell(product: ShowcaseProduct) {
    val accent = AvatarColors[product.id % AvatarColors.size]
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = CellPadding)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.16f)),
        ) {
            Text(
                product.name
                    .split(" ")
                    .take(2)
                    .joinToString("") { it.take(1) },
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                product.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                product.sku,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A value shown as a coloured chip with an icon rather than as text. */
@Composable
private fun StatusChip(status: ShowcaseStatus) {
    val colors = statusColors(status, dark = MaterialTheme.colorScheme.surface.isDark())
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(colors.container)
                .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Icon(
            painter =
                painterResource(
                    when (status) {
                        ShowcaseStatus.InStock -> TableIcons.Check
                        ShowcaseStatus.Low -> TableIcons.Warning
                        ShowcaseStatus.Out -> TableIcons.ErrorOutline
                    },
                ),
            contentDescription = null,
            tint = colors.content,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(status.title, color = colors.content, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

private class ChipColors(
    val content: Color,
    val container: Color,
)

private fun statusColors(
    status: ShowcaseStatus,
    dark: Boolean,
): ChipColors =
    when (status) {
        ShowcaseStatus.InStock -> {
            if (dark) {
                ChipColors(
                    Color(0xFF7DDC8C),
                    Color(0x332E7D32),
                )
            } else {
                ChipColors(Color(0xFF1B6B2F), Color(0xFFDDF3E0))
            }
        }

        ShowcaseStatus.Low -> {
            if (dark) {
                ChipColors(
                    Color(0xFFFFC870),
                    Color(0x33FFA000),
                )
            } else {
                ChipColors(Color(0xFF8A5300), Color(0xFFFFEBC7))
            }
        }

        ShowcaseStatus.Out -> {
            if (dark) {
                ChipColors(
                    Color(0xFFFFB4AB),
                    Color(0x33B3261E),
                )
            } else {
                ChipColors(Color(0xFF8C1D18), Color(0xFFFDE2DF))
            }
        }
    }

private fun Color.isDark(): Boolean = 0.2126f * red + 0.7152f * green + 0.0722f * blue < 0.5f

@Composable
private fun StockCell(stock: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = CellPadding)) {
        LinearProgressIndicator(
            progress = { (stock / MAX_STOCK).coerceIn(0.03f, 1f) },
            modifier = Modifier.width(60.dp).height(6.dp),
            color = if (stock < 10) LowStockBar else MaterialTheme.colorScheme.primary,
            drawStopIndicator = {},
        )
        Spacer(Modifier.width(10.dp))
        Text(stock.toString(), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RatingCell(rating: Double) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = CellPadding)) {
        Icon(
            painter = painterResource(SampleIcons.Star),
            contentDescription = null,
            tint = RatingStar,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(rating.toString())
    }
}

@Composable
private fun Sparkline(values: List<Int>) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.width(72.dp).height(24.dp)) {
        val min = values.min().toFloat()
        val span = (values.max() - min).coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1)

        fun yOf(value: Int) = size.height - (value - min) / span * size.height
        val path = Path()
        values.forEachIndexed { i, v -> if (i == 0) path.moveTo(0f, yOf(v)) else path.lineTo(i * stepX, yOf(v)) }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, radius = 3.dp.toPx(), center = Offset(size.width, yOf(values.last())))
    }
}

@Composable
private fun CategoryHeader(
    category: ShowcaseCategory,
    rows: List<ShowcaseProduct>,
    collapsed: Boolean,
) {
    val inCategory = rows.filter { it.category == category }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Icon(
            painter = painterResource(if (collapsed) SampleIcons.ExpandMore else SampleIcons.ExpandLess),
            contentDescription = if (collapsed) "Expand ${category.title}" else "Collapse ${category.title}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(category.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        Text(
            "${inCategory.size} items · ${money(inCategory.sumOf { it.revenue })}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
