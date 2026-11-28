package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/**
 * The Analytics tag donut: the same [RankedDonut] as categories, over the period's
 * tags in [currency]. The "No tag" row has no Transactions filter, so it offers no
 * "View transactions".
 */
@Composable
fun TagPieChart(
    tags: List<TagData>,
    currency: String,
    modifier: Modifier = Modifier,
    onTagClick: (TagData) -> Unit = {}
) {
    // Keyed by position: a user tag named like the "No tag" row shares its label (#422).
    val entries = remember(tags) {
        tags.mapIndexed { index, tag ->
            DonutEntry(key = index.toString(), amount = tag.amount.toDouble(), drillable = !tag.isUntagged)
        }
    }
    RankedDonut(
        entries = entries,
        currency = currency,
        label = { entry -> tags[entry.key.toInt()].name },
        onViewTransactions = { entry -> tags.getOrNull(entry.key.toInt())?.let(onTagClick) },
        modifier = modifier,
    )
}
