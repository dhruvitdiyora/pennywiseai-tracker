package com.pennywiseai.tracker.presentation.analytics

import com.pennywiseai.tracker.ui.components.ChartReadoutAction
import com.pennywiseai.tracker.ui.components.ChartReadout
import com.pennywiseai.tracker.ui.components.ChartSelectionReadout
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.domain.model.TransactionTypeFilter
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * The selected period against the ones before it (upstream #1370): a change chip
 * ("12% less than October") and one bar per period. Drawn inside this fork's
 * Analytics summary card; both hide with amounts, since bar heights give them away.
 * Every figure is in the history's one currency.
 */

/** The change chip and the period bars for [history], or nothing while amounts are hidden. */
@Composable
internal fun PeriodHistorySection(
    history: PeriodHistory,
    typeFilter: TransactionTypeFilter,
    modifier: Modifier = Modifier,
    /** The picked period's start (upstream #1617); null when none is picked. */
    selectedStart: LocalDate? = null,
    onSelect: ((PeriodSpend?) -> Unit)? = null,
    onSeeTransactions: (PeriodSpend) -> Unit = {},
) {
    if (AmountPrivacy.hidden) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.smd)) {
        history.change?.let { PeriodChangeChip(change = it, kind = history.kind, typeFilter = typeFilter) }
        if (history.periods.size > 1) {
            PeriodBarChart(
                selectedKey = selectedStart,
                onSelect = onSelect?.let { select ->
                    { key: LocalDate? -> select(key?.let { k -> history.periods.firstOrNull { it.start == k } }) }
                },
                bars = history.periods.map { period ->
                    PeriodBar(
                        key = period.start,
                        label = period.shortLabel(history.kind),
                        spokenLabel = period.fullLabel(history.kind),
                        amount = period.amount,
                        hasData = period.hasData,
                    )
                },
                currency = history.currency,
            )
            // The picked period read out: its name and days, its total and, once it has
            // ended, the change from the one before; and its rows.
            val picked = selectedStart?.let { start -> history.periods.indexOfFirst { it.start == start } }?.takeIf { it >= 0 }
            val seeTransactions = stringResource(R.string.chart_selection_see_transactions)
            ChartSelectionReadout(
                readout = picked?.takeIf { onSelect != null }?.let { index ->
                    val period = history.periods[index]
                    val days = stringResource(
                        R.string.balance_chart_date_range,
                        period.start.format(AppDates.dayMonthFormatter()),
                        period.end.format(AppDates.dateFormatter())
                    )
                    val previous = history.periods.getOrNull(index - 1)
                    val change = previous?.takeIf { index < history.periods.lastIndex }
                        ?.let { PeriodChange.of(period.amount, it.amount, it, toDate = false) }
                    ChartReadout(
                        label = "${period.fullLabel(history.kind)} · $days",
                        amount = CurrencyFormatter.formatCurrency(period.amount, history.currency),
                        supporting = change?.let { periodChangeText(it, history.kind) },
                        primaryAction = ChartReadoutAction(seeTransactions) { onSeeTransactions(period) }
                    )
                },
                onClear = { onSelect?.invoke(null) },
            )
        }
    }
}

/** "12% less than October" for a finished period. */
@Composable
private fun periodChangeText(change: PeriodChange, kind: PeriodKind): String {
    val previous = change.previous.fullLabel(kind)
    return when {
        change.percent == 0 -> stringResource(R.string.analytics_change_same, previous)
        change.isUp -> stringResource(R.string.analytics_change_more, change.percent, previous)
        else -> stringResource(R.string.analytics_change_less, change.percent, previous)
    }
}

/** One bar of [PeriodBarChart]: a whole period's total, already labelled. */
@Immutable
internal data class PeriodBar(
    val key: LocalDate,
    val label: String,
    val spokenLabel: String,
    val amount: BigDecimal,
    val hasData: Boolean,
)

/**
 * One rounded pill per period, tonal bars with the selected (last) period solid, its
 * compact amount above and its name below. No axis: each bar carries its own figure.
 * A period with no data at all draws as a short empty stub.
 */
@Composable
internal fun PeriodBarChart(
    bars: List<PeriodBar>,
    currency: String,
    modifier: Modifier = Modifier,
    /** The picked bar (upstream #1617): ringed, its name bold; a bar with data selects, tapped again clears. */
    selectedKey: LocalDate? = null,
    onSelect: ((LocalDate?) -> Unit)? = null,
) {
    if (bars.isEmpty()) return
    val max = bars.maxOf { it.amount.toDouble() }.takeIf { it > 0.0 } ?: 1.0
    // One chart per currency: another currency's amounts share no axis with these.
    key(currency) {
        var grown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { grown = true }
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val scale = LocalDensity.current.fontScale
            val minBarWidth = Dimensions.Icon.avatar * scale
            val chartWidth = maxOf(maxWidth, minBarWidth * bars.size + Spacing.sm * bars.lastIndex)
            val scroll = rememberScrollState()
            LaunchedEffect(chartWidth) {
                if (chartWidth > maxWidth) scroll.scrollTo(scroll.maxValue)
            }
            Row(
                modifier = Modifier
                    .horizontalScroll(scroll)
                    .width(chartWidth)
                    .height(Dimensions.Component.insightsChartHeight),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.Bottom,
            ) {
                // One compact unit for every bar (the fork's chart rule), so "12K" and "0.8K" compare.
                val compact = CurrencyFormatter.chartFormatter(currency, bars.map { kotlin.math.abs(it.amount.toDouble()) })
                bars.forEachIndexed { index, bar ->
                    key(bar.key) {
                        PeriodBarColumn(
                            compact = compact,
                            bar = bar,
                            fraction = if (grown) (bar.amount.toDouble() / max).toFloat().coerceIn(0f, 1f) else 0f,
                            selected = index == bars.lastIndex,
                            currency = currency,
                            picked = bar.key == selectedKey,
                            onClick = onSelect?.takeIf { bar.hasData }?.let { select ->
                                { select(if (bar.key == selectedKey) null else bar.key) }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.PeriodBarColumn(
    compact: (Double) -> String,
    bar: PeriodBar,
    fraction: Float,
    selected: Boolean,
    currency: String,
    picked: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shown by animateFloatAsState(
        targetValue = fraction,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "period_bar",
    )
    val label = PennyWiseText.chartLabel
    val spokenValue = if (bar.hasData) {
        CurrencyFormatter.formatCurrency(bar.amount, currency)
    } else {
        stringResource(R.string.insights_no_transactions)
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .then(
                if (onClick != null) {
                    // At least a touch target wide: the bars of six periods share one card.
                    Modifier
                        .widthIn(min = Dimensions.Component.minTouchTarget)
                        .clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .clearAndSetSemantics {
                contentDescription = "${bar.spokenLabel}, $spokenValue"
                this.selected = picked
                if (onClick != null) onClick { onClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        // The selected period's value is already the card's total. formatAbbreviated
        // drops the sign; a negative period (net outflow) must still read negative.
        val value = if (bar.hasData && !selected) {
            val abbreviated = compact(kotlin.math.abs(bar.amount.toDouble()))
            if (bar.amount.signum() < 0) "-$abbreviated" else abbreviated
        } else {
            ""
        }
        Text(
            text = value,
            style = label,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = PennyWiseText.autoSizeFloor, maxFontSize = label.fontSize),
        )
        Spacer(Modifier.height(Spacing.xs))
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            Box(
                modifier = Modifier
                    .widthIn(max = Dimensions.Component.insightsBarMaxWidth)
                    .fillMaxWidth()
                    .then(
                        if (bar.hasData && bar.amount.signum() > 0) {
                            Modifier
                                .heightIn(min = Dimensions.Component.insightsBarMinHeight)
                                .fillMaxHeight(shown)
                        } else {
                            Modifier.height(Dimensions.Component.progressBarHeight)
                        }
                    )
                    .clip(CircleShape)
                    .then(
                        // The picked period keeps its fill and gains a ring.
                        if (picked) Modifier.border(Dimensions.Component.chartSelectionRing, colors.onSurface, CircleShape)
                        else Modifier
                    )
                    .background(
                        when {
                            !bar.hasData || bar.amount.signum() <= 0 -> colors.surfaceContainerHighest
                            selected -> colors.primary
                            else -> colors.primaryContainer
                        }
                    )
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = bar.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (picked) FontWeight.Bold else null,
            color = if (picked) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * "12% less than October": green when the change is good for this view (less
 * spending, more income), error-tinted when it's bad, neutral otherwise.
 */
@Composable
private fun PeriodChangeChip(change: PeriodChange, kind: PeriodKind, typeFilter: TransactionTypeFilter) {
    val previous = change.previous.fullLabel(kind)
    val text = when {
        change.percent == 0 && change.toDate -> stringResource(R.string.analytics_change_same_so_far, previous)
        change.percent == 0 -> stringResource(R.string.analytics_change_same, previous)
        change.isUp && change.toDate -> stringResource(R.string.analytics_change_more_so_far, change.percent, previous)
        change.isUp -> stringResource(R.string.analytics_change_more, change.percent, previous)
        change.toDate -> stringResource(R.string.analytics_change_less_so_far, change.percent, previous)
        else -> stringResource(R.string.analytics_change_less, change.percent, previous)
    }
    val spendView = typeFilter == TransactionTypeFilter.EXPENSE ||
        typeFilter == TransactionTypeFilter.SPENDING ||
        typeFilter == TransactionTypeFilter.CREDIT
    val good = when {
        change.percent == 0 -> null
        spendView -> !change.isUp
        typeFilter == TransactionTypeFilter.INCOME -> change.isUp
        else -> null
    }
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (good) {
        // Green ink isn't checked on its own tint; the arrow and words carry the direction.
        true -> colors.success.copy(alpha = Dimensions.Alpha.ghost) to colors.onSurface
        false -> colors.errorContainer to colors.onErrorContainer
        null -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    StatusPill(
        text = text,
        container = container,
        content = content,
        icon = when {
            change.percent == 0 -> Icons.AutoMirrored.Filled.TrendingFlat
            change.isUp -> Icons.AutoMirrored.Filled.TrendingUp
            else -> Icons.AutoMirrored.Filled.TrendingDown
        },
    )
}

@Composable
private fun StatusPill(text: String, container: Color, content: Color, icon: ImageVector) {
    Surface(shape = CircleShape, color = container, contentColor = content) {
        Row(
            modifier = Modifier
                .heightIn(min = Dimensions.Component.statusChipHeight)
                .padding(start = Spacing.sm, end = Spacing.smd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
            Text(text = text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The month a budget cycle mostly falls in: a 25 Oct - 24 Nov cycle is November. */
private fun PeriodSpend.midpoint() = start.plusDays(ChronoUnit.DAYS.between(start, end) / 2)

/** A financial year by the year it ends in ("FY26" for Apr 2025 - Mar 2026). */
@Composable
private fun PeriodSpend.fyLabel(): String =
    stringResource(R.string.analytics_fy_short, "%02d".format((start.year + 1) % 100))

/** A bar's caption: "Nov", or "FY26". */
@Composable
internal fun PeriodSpend.shortLabel(kind: PeriodKind): String = when (kind) {
    PeriodKind.CYCLE -> midpoint().format(AppDates.pattern("MMM"))
    PeriodKind.FINANCIAL_YEAR -> fyLabel()
}

/** A period in a sentence: "November", or "FY26". */
@Composable
internal fun PeriodSpend.fullLabel(kind: PeriodKind): String = when (kind) {
    PeriodKind.CYCLE -> midpoint().format(AppDates.pattern("MMMM"))
    PeriodKind.FINANCIAL_YEAR -> fyLabel()
}
