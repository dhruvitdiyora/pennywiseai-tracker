package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.ui.components.CategoryIcon
import com.pennywiseai.tracker.ui.icons.categoryLabel

/**
 * The Analytics category donut: [RankedDonut] over the period's categories, all in
 * [currency]. Slice colours go by rank, not by each category's own colour, so
 * neighbouring slices never share a hue. "View transactions" on the selected slice
 * opens that category's transactions.
 */
@Composable
fun CategoryPieChart(
    categories: List<CategoryData>,
    currency: String,
    modifier: Modifier = Modifier,
    onCategoryClick: (CategoryData) -> Unit = {},
    /** Opens the selected category's details sheet; null offers no Details. */
    onCategoryDetails: ((CategoryData) -> Unit)? = null
) {
    val entries = remember(categories) {
        categories.map { DonutEntry(key = it.name, amount = it.amount.toDouble()) }
    }
    RankedDonut(
        entries = entries,
        currency = currency,
        label = { categoryLabel(it.key) },
        onViewTransactions = { entry -> categories.find { it.name == entry.key }?.let(onCategoryClick) },
        icon = { entry, _ -> CategoryIcon(category = entry.key, size = 16.dp) },
        onDetails = onCategoryDetails?.let { open ->
            { entry -> categories.find { it.name == entry.key }?.let(open) }
        },
        modifier = modifier,
    )
}
