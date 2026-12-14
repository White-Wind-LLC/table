package ua.wwind.table.sample.docs

/** Invented catalogue behind the README image. */
internal enum class ShowcaseCategory(
    val title: String,
) {
    Audio("Audio"),
    Outdoor("Outdoor"),
    Home("Home & Kitchen"),
    Books("Books"),
}

internal enum class ShowcaseStatus(
    val title: String,
) {
    InStock("In stock"),
    Low("Low stock"),
    Out("Out of stock"),
}

internal data class ShowcaseProduct(
    val id: Int,
    val name: String,
    val sku: String,
    val category: ShowcaseCategory,
    val stock: Int,
    val price: Double,
    val sold: Int,
    val rating: Double,
    /** Daily sales of the last seven days, for the sparkline. */
    val trend: List<Int>,
) {
    val revenue: Double get() = price * sold

    val status: ShowcaseStatus
        get() =
            when {
                stock == 0 -> ShowcaseStatus.Out
                stock < LOW_STOCK -> ShowcaseStatus.Low
                else -> ShowcaseStatus.InStock
            }

    private companion object {
        const val LOW_STOCK = 10
    }
}

internal enum class ShowcaseColumn { Check, Product, Status, Stock, Price, Sold, Rating, Trend, Revenue }

/** What the cells, headers and footers read besides the row itself. */
internal data class ShowcaseTableData(
    val rows: List<ShowcaseProduct>,
    val selectedIds: Set<Int>,
)

internal val showcaseProducts: List<ShowcaseProduct> =
    listOf(
        ShowcaseProduct(
            1,
            "Aurora Wireless Headphones",
            "AU-1042",
            ShowcaseCategory.Audio,
            84,
            149.0,
            1240,
            4.8,
            listOf(3, 4, 4, 6, 5, 7, 9),
        ),
        ShowcaseProduct(
            2,
            "Pulse Mini Speaker",
            "AU-2210",
            ShowcaseCategory.Audio,
            9,
            59.0,
            2315,
            4.5,
            listOf(6, 5, 7, 6, 8, 7, 8),
        ),
        ShowcaseProduct(
            3,
            "Studio Monitor S5",
            "AU-3307",
            ShowcaseCategory.Audio,
            36,
            329.0,
            412,
            4.7,
            listOf(2, 3, 3, 4, 4, 5, 6),
        ),
        ShowcaseProduct(
            4,
            "Brewmaster Pour-Over Kit",
            "HK-0811",
            ShowcaseCategory.Home,
            120,
            45.0,
            1876,
            4.6,
            listOf(5, 6, 5, 7, 8, 8, 9),
        ),
        ShowcaseProduct(
            5,
            "Linen Throw Blanket",
            "HK-1290",
            ShowcaseCategory.Home,
            0,
            79.0,
            933,
            4.4,
            listOf(7, 6, 6, 5, 6, 5, 4),
        ),
        ShowcaseProduct(
            6,
            "Cast Iron Skillet 26 cm",
            "HK-3318",
            ShowcaseCategory.Home,
            64,
            54.0,
            1502,
            4.9,
            listOf(4, 5, 6, 6, 7, 8, 8),
        ),
        ShowcaseProduct(
            7,
            "Trailblazer 30L Backpack",
            "OD-0420",
            ShowcaseCategory.Outdoor,
            47,
            119.0,
            688,
            4.6,
            listOf(3, 3, 4, 5, 5, 6, 7),
        ),
        ShowcaseProduct(
            8,
            "Summit Trekking Poles",
            "OD-1175",
            ShowcaseCategory.Outdoor,
            0,
            89.0,
            354,
            4.5,
            listOf(5, 4, 4, 3, 4, 3, 3),
        ),
        ShowcaseProduct(
            9,
            "The Quiet Algorithm",
            "BK-5521",
            ShowcaseCategory.Books,
            210,
            24.0,
            3120,
            4.7,
            listOf(4, 6, 7, 7, 8, 9, 9),
        ),
        ShowcaseProduct(
            10,
            "Field Notes on Design",
            "BK-6034",
            ShowcaseCategory.Books,
            95,
            32.0,
            1410,
            4.5,
            listOf(5, 5, 6, 6, 6, 7, 7),
        ),
        ShowcaseProduct(
            11,
            "Weekend Pasta Cookbook",
            "BK-7712",
            ShowcaseCategory.Books,
            48,
            28.0,
            820,
            4.1,
            listOf(3, 3, 2, 3, 4, 3, 3),
        ),
    )

/** The filters the image shows as active chips; [showcaseRows] applies the same ones. */
internal const val SHOWCASE_MIN_RATING = 4.4
internal const val SHOWCASE_MIN_PRICE = 20.0
internal const val SHOWCASE_MAX_PRICE = 400.0

internal val showcaseSelectedIds: Set<Int> = setOf(1, 4, 9)

/** Filtered like the chips say, grouped by category, by revenue descending inside each one. */
internal val showcaseRows: List<ShowcaseProduct> =
    showcaseProducts
        .filter { it.rating >= SHOWCASE_MIN_RATING && it.price in SHOWCASE_MIN_PRICE..SHOWCASE_MAX_PRICE }
        .sortedWith(compareBy<ShowcaseProduct> { it.category.ordinal }.thenByDescending { it.revenue })

/** Whole dollars with thousands separators, independent of the JVM locale. */
internal fun money(value: Double): String =
    "$" +
        value
            .toLong()
            .toString()
            .reversed()
            .chunked(3)
            .joinToString(",")
            .reversed()
