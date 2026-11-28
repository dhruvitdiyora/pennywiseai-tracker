package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.components.CategoryIcon
import com.pennywiseai.tracker.ui.components.ExpandableList
import com.pennywiseai.tracker.ui.effects.BlurredAnimatedVisibility
import com.pennywiseai.tracker.ui.icons.CategoryMapping
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import ir.ehsannarmani.compose_charts.PieChart
import ir.ehsannarmani.compose_charts.models.LabelHelperProperties
import ir.ehsannarmani.compose_charts.models.Pie
import java.math.BigDecimal

/**
 * Ring width for the Analytics donuts (category and tag): a fine Cashiro-style
 * ring, so the slices read as an outline around the selected-category icon
 * rather than a heavy band.
 */
internal val DONUT_RING_WIDTH = 8.dp

@Composable
fun CategoryPieChart(
    categories: List<CategoryData>,
    currency: String,
    modifier: Modifier = Modifier,
    onCategoryClick: (CategoryData) -> Unit = {}
) {
    if (categories.isEmpty()) return

    val total = categories.fold(BigDecimal.ZERO) { acc, cat -> acc + cat.amount }.toDouble()
    if (total == 0.0) return

    // One ordering (largest first) feeds both the ring and the legend, so a
    // segment's colour always matches its legend row and none is hidden.
    // Slice scale is the tap-to-select pop (1 → selectedScale), not the data sweep.
    // Slices are data: every sweep, colour and select pop runs on effects specs,
    // so an arc never bounces past its share.
    val motion = MaterialTheme.motionScheme
    val pieData = remember(categories) {
        val sorted = categories.sortedByDescending { it.amount }
        // Two greens side by side on a thin ring read as one slice: near-identical
        // hues are turned apart (the legend uses the same colours).
        val sliceColors = distinctSliceColors(sorted.map { CategoryMapping.colorFor(it.name, it.color) })
        sorted.mapIndexed { index, category ->
            val sliceColor = sliceColors[index]
            Pie(
                label = category.name,
                data = category.amount.toDouble(),
                color = sliceColor,
                selectedColor = sliceColor.copy(alpha = 0.8f),
                selected = false,
                scaleAnimEnterSpec = motion.fastEffectsSpec(),
                colorAnimEnterSpec = motion.fastEffectsSpec(),
                spaceDegreeAnimEnterSpec = motion.fastEffectsSpec(),
                scaleAnimExitSpec = motion.fastEffectsSpec(),
                colorAnimExitSpec = motion.fastEffectsSpec(),
                spaceDegreeAnimExitSpec = motion.fastEffectsSpec()
            )
        }
    }

    var chartData by remember(pieData) { mutableStateOf(pieData) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp)
            .padding(Spacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1.2f)
                .heightIn(min = 184.dp),
            contentAlignment = Alignment.Center
        ) {
            PieChart(
                modifier = Modifier.size(160.dp),
                data = chartData,
                onPieClick = { clickedPie ->
                    val pieIndex = chartData.indexOf(clickedPie)
                    chartData = chartData.mapIndexed { index, pie ->
                        pie.copy(selected = index == pieIndex)
                    }
                    val categoryName = clickedPie.label ?: return@PieChart
                    categories.find { it.name == categoryName }?.let(onCategoryClick)
                },
                selectedScale = 1.1f,
                scaleAnimEnterSpec = motion.fastEffectsSpec(),
                colorAnimEnterSpec = motion.fastEffectsSpec(),
                spaceDegreeAnimEnterSpec = motion.fastEffectsSpec(),
                scaleAnimExitSpec = motion.fastEffectsSpec(),
                colorAnimExitSpec = motion.fastEffectsSpec(),
                spaceDegreeAnimExitSpec = motion.fastEffectsSpec(),
                // The built-in label helper repeats the legend beside us, truncated to
                // "Groc…" / "Mobi…" — unreadable, and it squeezes the donut.
                labelHelperProperties = LabelHelperProperties(enabled = false),
                style = Pie.Style.Stroke(width = DONUT_RING_WIDTH)
            )

            val selectedPie = chartData.find { it.selected }
            // At rest the ring frames the period's total, not an empty hole; a
            // tapped slice swaps it for that category's icon.
            BlurredAnimatedVisibility(
                visible = selectedPie == null,
                enter = fadeIn(motion.defaultEffectsSpec()),
                exit = fadeOut(motion.fastEffectsSpec()),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = CurrencyFormatter.formatAbbreviated(total, currency),
                    style = PennyWiseText.amountMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
            BlurredAnimatedVisibility(
                visible = selectedPie != null,
                enter = fadeIn(motion.defaultEffectsSpec()),
                exit = fadeOut(motion.fastEffectsSpec()),
                modifier = Modifier.align(Alignment.Center)
            ) {
                // Moving the selection to another slice crossfades the centre icon.
                Crossfade(
                    targetState = selectedPie,
                    animationSpec = motion.defaultEffectsSpec(),
                    label = "pie_centre"
                ) { pie ->
                    val label = pie?.label ?: return@Crossfade
                    CategoryIcon(
                        category = label,
                        size = 32.dp,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(pie.color.copy(alpha = 0.2f))
                            .padding(12.dp)
                    )
                }
            }
        }

        // A plain list, not a LazyColumn: a fixed-height scroller inside the scrolling
        // Analytics screen trapped the drag. The rest opens below, like the list view.
        ExpandableList(
            items = chartData.sortedByDescending { it.data },
            visibleItemCount = 5,
            itemSpacing = Spacing.none,
            modifier = Modifier
                .weight(1f)
                .padding(start = Spacing.md)
        ) { pie ->
            PieLegendItem(
                label = pie.label ?: stringResource(R.string.analytics_pie_unknown),
                value = pie.data,
                color = pie.color,
                isSelected = pie.selected,
                currency = currency,
                totalAmount = total,
                onClick = {
                    val pieIndex = chartData.indexOf(pie)
                    chartData = chartData.mapIndexed { index, p ->
                        p.copy(selected = index == pieIndex)
                    }
                    val categoryName = pie.label ?: return@PieLegendItem
                    categories.find { it.name == categoryName }?.let(onCategoryClick)
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PieLegendItem(
    label: String,
    value: Double,
    color: Color,
    currency: String,
    isSelected: Boolean,
    totalAmount: Double,
    onClick: () -> Unit
) {
    val percentage = (value / totalAmount * 100).toInt()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .padding(vertical = Spacing.xs)
            .clip(MaterialTheme.shapes.small)
            // Clickable before the inner padding, so the whole highlighted
            // row (not just its inset content) takes the tap and the ripple.
            .clickable(onClick = onClick)
            .background(
                if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh
                else Color.Transparent
            )
            .padding(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The category's own icon rather than a bare swatch (#827), in a disc of
        // the slice colour so the row still maps to the chart. The disc carries
        // the colour rather than the glyph, because a custom emoji (#760) can't
        // be tinted and would otherwise leave the row with no slice marker at
        // all. Same treatment as the category list below the chart.
        // A full-strength ring of the slice colour is the legend's swatch: the
        // pale wash alone was too faint to match a row to its arc.
        Box(
            modifier = Modifier
                .size(Dimensions.Icon.medium)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.18f))
                .border(Dimensions.Component.dividerThicknessEmphasis, color, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            CategoryIcon(
                category = label,
                size = Dimensions.Icon.small,
                tint = color
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = categoryLabel(label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // Each figure stays whole; the percentage moves to the next line when it
            // doesn't fit. In Arabic "(١٠٠%)" broke before its closing parenthesis (#1057).
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = CurrencyFormatter.formatAbbreviated(value, currency),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = false
                )
                Text(
                    // A real but sub-1% slice reads "<1%", not a misleading "0%".
                    text = if (value > 0.0 && percentage == 0) {
                        stringResource(R.string.analytics_pie_percent_below_one)
                    } else {
                        stringResource(R.string.analytics_pie_percent, percentage)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = false
                )
            }
        }
    }
}
