package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.contacts.LocalMerchantDisplay
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.CategoryIcon
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.icons.CategoryMapping
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Filter
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat

/**
 * A tapped category on Analytics (upstream #1554): its total for the period, share,
 * row count and average, and its biggest merchants (each opens its rows). Our
 * sheet, illustrated category icon and grouped rows. [onFocus], when set, narrows
 * the whole page to the category; [onSeeTransactions] opens the category's rows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryDetailSheet(
    category: CategoryData,
    currency: String,
    onMerchantClick: (String) -> Unit,
    onSeeTransactions: () -> Unit,
    onFocus: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val merchantDisplay = LocalMerchantDisplay.current
    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(horizontal = Dimensions.Padding.dialog),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
        ) {
            item(key = "header") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = Spacing.sm, bottom = Spacing.md)
                ) {
                    // Our rounded-square tonal tile, as the breakdown rows draw it.
                    val tone = CategoryMapping.colorFor(category.name, category.color)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(Dimensions.Icon.avatar)
                            .background(tone.copy(alpha = 0.16f), MaterialTheme.shapes.medium)
                    ) {
                        CategoryIcon(category = category.name, size = Dimensions.Icon.medium, decorative = true)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                        Text(
                            text = categoryLabel(category.name),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = CurrencyFormatter.formatCurrency(category.amount, currency),
                            style = PennyWiseText.amountLarge
                        )
                    }
                }
            }
            item(key = "stats") {
                val count = category.transactionCount
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    modifier = Modifier.padding(bottom = Spacing.md)
                ) {
                    // A share gives away the proportions hidden amounts keep to themselves.
                    if (!AmountPrivacy.hidden) {
                        StatTile(
                            label = stringResource(R.string.insights_category_share_label),
                            // The donut's own format, so the sheet and the slice it opened from agree.
                            value = formatDonutShare(category.percentage / 100f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    StatTile(
                        label = stringResource(R.string.insights_category_count_label),
                        value = NumberFormat.getIntegerInstance().format(count),
                        modifier = Modifier.weight(1f)
                    )
                    if (count > 0) {
                        StatTile(
                            label = stringResource(R.string.insights_category_average_label),
                            value = CurrencyFormatter.formatCurrency(
                                category.amount.divide(BigDecimal(count), 2, RoundingMode.HALF_UP),
                                currency
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            if (category.topMerchants.isNotEmpty()) {
                item(key = "merchantsHeader") {
                    Text(
                        text = stringResource(R.string.insights_category_top_merchants),
                        style = PennyWiseText.sectionHeader,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .padding(start = Spacing.xs, bottom = Spacing.xs)
                            .semantics { heading() }
                    )
                }
                itemsIndexed(category.topMerchants, key = { _, m -> "merchant-${m.name}" }) { index, merchant ->
                    GroupedRow(
                        position = ListItemPosition.from(index, category.topMerchants.size),
                        onClick = { onMerchantClick(merchant.name) },
                        horizontalArrangement = Arrangement.spacedBy(Spacing.smd)
                    ) {
                        BrandIcon(merchantName = merchant.name, size = Dimensions.Icon.avatar, showBackground = true)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                            Text(
                                text = merchantDisplay(merchant.name) ?: merchant.name,
                                style = PennyWiseText.rowTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.analytics_transaction_count,
                                    merchant.transactionCount,
                                    merchant.transactionCount
                                ),
                                style = PennyWiseText.rowSubtitle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = CurrencyFormatter.formatCurrency(merchant.amount, currency),
                            style = PennyWiseText.amountRow
                        )
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.dialog)
                .padding(top = Spacing.md, bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Button(
                onClick = onSeeTransactions,
                colors = pennyWiseWideButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimensions.Component.fab)
            ) {
                Icon(Iconax.Receipt1, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                Text(
                    text = stringResource(R.string.insights_category_see_transactions),
                    modifier = Modifier.padding(start = Spacing.sm)
                )
            }
            if (onFocus != null) {
                FilledTonalButton(
                    onClick = onFocus,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Dimensions.Component.fab)
                ) {
                    Icon(Iconax.Filter, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                    Text(
                        text = stringResource(R.string.insights_category_focus),
                        modifier = Modifier.padding(start = Spacing.sm)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.smd, vertical = Spacing.smd),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            Text(
                text = label,
                style = PennyWiseText.metadata,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = PennyWiseText.amountRow,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
