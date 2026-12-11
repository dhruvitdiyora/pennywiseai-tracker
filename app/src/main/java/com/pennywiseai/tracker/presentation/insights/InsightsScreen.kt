package com.pennywiseai.tracker.presentation.insights

import androidx.compose.runtime.LaunchedEffect
import java.time.LocalDate
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.ui.components.ClearSelectionOnBack
import com.pennywiseai.tracker.ui.components.ScopedChartDate
import com.pennywiseai.tracker.ui.components.ChartReadoutAction
import com.pennywiseai.tracker.ui.components.ChartReadout
import com.pennywiseai.tracker.ui.components.ChartSelectionReadout
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.domain.insights.Insight
import com.pennywiseai.tracker.domain.insights.InsightAction
import com.pennywiseai.tracker.domain.insights.InsightFact
import com.pennywiseai.tracker.domain.insights.InsightRules
import com.pennywiseai.tracker.domain.insights.InsightSeverity
import com.pennywiseai.tracker.domain.model.TransactionTypeFilter
import com.pennywiseai.tracker.domain.review.CycleTotal
import com.pennywiseai.tracker.domain.review.ReviewRange
import com.pennywiseai.tracker.domain.review.isCalendarMonth
import com.pennywiseai.tracker.ui.components.ConnectedChoiceRow
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.chromaticOr
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Clock
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.FavoriteChart
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.icons.iconax.StatusUp
import com.pennywiseai.tracker.ui.icons.iconax.Tag
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.ui.theme.warning
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.DateRangeUtils
import kotlinx.coroutines.launch
import java.math.BigDecimal

/**
 * What needs attention this cycle, why, and where to fix it, for one currency at a
 * time. Everything is worked out on the phone from what PennyWise already holds.
 */
@Composable
fun InsightsScreen(
    onNavigateBack: () -> Unit,
    onAction: (InsightAction) -> Unit,
    viewModel: InsightsViewModel = hiltViewModel(),
    /** A cycle bar's transactions (upstream #1617): its days, currency, type view and profile. */
    onOpenTransactions: (CycleDrillDown) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val dismissedMessage = stringResource(R.string.insights_dismissed)
    val undoLabel = stringResource(R.string.insights_undo)
    LifecycleResumeEffect(Unit) {
        viewModel.refreshDate()
        onPauseOrDispose { }
    }

    PennyWiseScaffold(
        title = stringResource(R.string.insights_title),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.insights_back),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val loaded = state
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                loaded == null -> LoadingIndicator(Modifier.align(Alignment.Center))
                loaded.isEmpty -> PennyWiseEmptyState(
                    icon = Iconax.StatusUp,
                    headline = stringResource(
                        if (loaded.hasHistory) R.string.insights_quiet_headline else R.string.insights_empty_headline
                    ),
                    description = stringResource(
                        if (loaded.hasHistory) R.string.insights_quiet_body else R.string.insights_empty_body
                    ),
                )
                else -> InsightsContent(
                    state = loaded,
                    onSelectCurrency = viewModel::selectCurrency,
                    onAction = onAction,
                    onOpenTransactions = onOpenTransactions,
                    onDismiss = { id ->
                        viewModel.dismiss(id)
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val result = snackbarHostState.showSnackbar(
                                dismissedMessage,
                                actionLabel = undoLabel,
                                duration = SnackbarDuration.Long,
                            )
                            if (result == SnackbarResult.ActionPerformed) viewModel.restore(id)
                        }
                    },
                    onRestore = { id ->
                        // Brought back by hand: an Undo still on screen would offer nothing.
                        snackbarHostState.currentSnackbarData?.dismiss()
                        viewModel.restore(id)
                    },
                )
            }
        }
    }
}

@Composable
private fun InsightsContent(
    state: InsightsUiState,
    onSelectCurrency: (String) -> Unit,
    onAction: (InsightAction) -> Unit,
    onOpenTransactions: (CycleDrillDown) -> Unit = {},
    onDismiss: (String) -> Unit,
    onRestore: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var showDismissed by rememberSaveable { mutableStateOf(false) }
    // Income beside spending (#1733): the selected cycle, saved with the figures it was picked
    // in (currency, cycle, profile, what counts as spent); hidden amounts or Back drop it.
    val flowScope = listOf(state.currency, state.range.start, state.range.end, state.profileId, state.spendFilter)
        .joinToString("|")
    var flowSelection by rememberSaveable { mutableStateOf<String?>(null) }
    val flowShown = !AmountPrivacy.hidden && showsIncomeAndSpending(state.cycles)
    val selectedFlowCycle = ScopedChartDate.decode(flowSelection)?.dayIn(flowScope)
        ?.let { day -> state.cycles.firstOrNull { it.start == day && it.hasChartActivity } }
        ?.takeIf { flowShown }
    if (flowSelection != null && selectedFlowCycle == null) {
        LaunchedEffect(flowSelection) { flowSelection = null }
    }
    ClearSelectionOnBack(selected = selectedFlowCycle != null) { flowSelection = null }
    var showAllHeadsUp by rememberSaveable { mutableStateOf(false) }
    val sections = InsightSeverity.entries.mapNotNull { severity ->
        state.insights.filter { it.severity == severity }.takeIf { it.isNotEmpty() }?.let { severity to it }
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = Dimensions.Padding.content,
            end = Dimensions.Padding.content,
            bottom = Spacing.Layout.scrollBottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (state.currencies.size > 1 && state.currency != null) {
            item(key = "currencies") {
                ConnectedChoiceRow(
                    options = state.currencies,
                    selected = state.currency,
                    onSelect = onSelectCurrency,
                    label = { it },
                    fillMaxWidth = false,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                )
            }
        }
        item(key = "summary") { PeriodSummaryCard(state, onOpenTransactions) }
        val flowCurrency = state.currency
        if (flowShown && flowCurrency != null) {
            item(key = "flow") {
                val openCycle = { cycle: CycleTotal, type: TransactionTypeFilter ->
                    onOpenTransactions(CycleDrillDown(flowCurrency, cycle.start, cycle.end, type, state.profileId))
                }
                IncomeSpendCard(
                    cycles = state.cycles,
                    currency = flowCurrency,
                    selectedCycle = selectedFlowCycle?.start,
                    onSelectCycle = { flowSelection = it?.let { day -> ScopedChartDate(day, flowScope).encode() } },
                    onSeeSpending = { openCycle(it, state.spendFilter) },
                    onSeeIncome = { openCycle(it, TransactionTypeFilter.INCOME) },
                    modifier = Modifier.animateItem(),
                )
            }
        }

        if (sections.isEmpty()) {
            item(key = "clear") {
                Text(
                    text = stringResource(R.string.insights_all_clear),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md),
                )
            }
        }
        sections.forEach { (severity, insights) ->
            // Heads-ups can pile up (several spikes, large spends, bills): the first few, in
            // the rules' order of importance, and the rest a tap away.
            val hidden = if (severity == InsightSeverity.WARNING) insights.size - HEADS_UP_SHOWN else 0
            val shown = if (hidden > 0 && !showAllHeadsUp) insights.take(HEADS_UP_SHOWN) else insights
            item(key = "header_${severity.name}") { SeverityHeader(severity) }
            items(shown, key = { it.id }) { insight ->
                InsightCard(
                    insight = insight,
                    expanded = expanded == insight.id,
                    onToggle = { expanded = if (expanded == insight.id) null else insight.id },
                    onAction = onAction,
                    secondaryLabel = stringResource(R.string.insights_dismiss),
                    onSecondary = { onDismiss(insight.id) },
                    modifier = Modifier.animateItem(),
                )
            }
            if (hidden > 0) {
                item(key = "more_${severity.name}") {
                    TextButton(
                        onClick = { showAllHeadsUp = !showAllHeadsUp },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().animateItem(),
                    ) {
                        Text(
                            if (showAllHeadsUp) stringResource(R.string.insights_show_fewer)
                            else pluralStringResource(R.plurals.insights_show_more, hidden, hidden)
                        )
                    }
                }
            }
        }

        if (state.dismissed.isNotEmpty()) {
            item(key = "dismissed_toggle") {
                TextButton(
                    onClick = { showDismissed = !showDismissed },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (showDismissed) stringResource(R.string.insights_hide_dismissed)
                        else stringResource(R.string.insights_show_dismissed, state.dismissed.size)
                    )
                }
            }
            if (showDismissed) {
                items(state.dismissed, key = { "dismissed_${it.id}" }) { insight ->
                    InsightCard(
                        insight = insight,
                        expanded = expanded == insight.id,
                        onToggle = { expanded = if (expanded == insight.id) null else insight.id },
                        onAction = onAction,
                        secondaryLabel = stringResource(R.string.insights_restore),
                        onSecondary = { onRestore(insight.id) },
                        dismissed = true,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }

        // Upstream's "Until payday" figure (#1453), one currency, before the coverage note.
        state.paydayProjection?.let { projection ->
            item(key = "payday") { PaydayProjectionCard(projection, Modifier.animateItem()) }
        }

        item(key = "coverage") {
            Text(
                text = stringResource(R.string.insights_coverage),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A cycle with rows to inspect; a fully refunded one still has spending rows (#1733). */
internal val CycleTotal.hasChartActivity: Boolean get() = hasActivity || byCategory.isNotEmpty()

/** This cycle's income, spending and what's left of it, with the last cycles for scale. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodSummaryCard(state: InsightsUiState, onOpenTransactions: (CycleDrillDown) -> Unit = {}) {
    val currency = state.currency ?: return
    // The picked cycle, saved with the figures it was picked in (currency, type view, profile):
    // another of those, hidden amounts or Back drops it.
    val cycleScope = "$currency|${state.spendFilter}|${state.profileId}"
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val pickedStart = picked
        ?.takeIf { !AmountPrivacy.hidden && it.substringBeforeLast('|') == cycleScope }
        ?.let { runCatching { LocalDate.parse(it.substringAfterLast('|')) }.getOrNull() }
        ?.takeIf { start -> state.cycles.any { it.start == start && it.hasActivity } }
    LaunchedEffect(pickedStart == null) { if (pickedStart == null) picked = null }
    ClearSelectionOnBack(selected = pickedStart != null) { picked = null }
    val review = state.review
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "${stringResource(R.string.insights_this_cycle)} · ${periodLabel(state.range)}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = CurrencyFormatter.formatCurrency(review?.spent ?: BigDecimal.ZERO, currency),
            style = PennyWiseText.amountLarge,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = PennyWiseText.autoSizeFloor,
                maxFontSize = PennyWiseText.amountLarge.fontSize,
            ),
            modifier = Modifier.padding(top = Spacing.xs),
        )
        Text(
            text = stringResource(R.string.insights_spent),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val income = review?.income?.takeIf { it.signum() > 0 }
        val subscriptions = state.subscriptionsMonthly
        val runway = state.runway
        if (income != null || subscriptions != null || runway != null) {
            val figures = buildList {
                if (income != null && review != null) {
                    val saved = income - review.spent
                    add(stringResource(R.string.insights_income) to CurrencyFormatter.formatCurrency(income, currency))
                    add(stringResource(R.string.insights_saved) to CurrencyFormatter.formatCurrency(saved, currency))
                    add(stringResource(R.string.insights_savings_rate) to percent(InsightRules.savingsPercent(saved, income)))
                }
                subscriptions?.let { add(stringResource(R.string.insights_subscriptions_monthly) to it.format()) }
                // Once on the page (#413): when "Doing well" has its own card for it,
                // the summary leaves it out.
                val runwayCard = state.insights.any { it.fact is InsightFact.MoneyLasts }
                runway?.takeUnless { runwayCard }?.let {
                    add(stringResource(R.string.insights_runway) to runwayLength(it.months, it.lowConfidence))
                }
            }
            // A two-column grid, so every figure starts on the same column line
            // (a flow row let each wrap wherever its width ran out).
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                figures.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                    ) {
                        pair.forEach { (label, value) ->
                            Box(Modifier.weight(1f)) { Figure(label, value) }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (state.cycles.count { it.hasActivity } > 1) {
            CycleBars(
                cycles = state.cycles,
                currency = currency,
                selectedStart = pickedStart,
                onSelect = { cycle: CycleTotal? -> picked = cycle?.let { "$cycleScope|${it.start}" } }
                    .takeUnless { AmountPrivacy.hidden },
            )
            val index = pickedStart?.let { start -> state.cycles.indexOfFirst { it.start == start } }?.takeIf { it >= 0 }
            val seeTransactions = stringResource(R.string.chart_selection_see_transactions)
            ChartSelectionReadout(
                readout = index?.let {
                    val cycle = state.cycles[it]
                    val previous = state.cycles.getOrNull(it - 1)?.takeIf { _ -> it < state.cycles.lastIndex }
                    ChartReadout(
                        label = DateRangeUtils.formatDateRange(cycle.start, cycle.end),
                        amount = CurrencyFormatter.formatCurrency(cycle.spent, currency),
                        supporting = previous?.takeIf { p -> p.spent.signum() > 0 }?.let { p ->
                            val change = (cycle.spent - p.spent).abs().multiply(BigDecimal(100))
                                .divide(p.spent, 0, java.math.RoundingMode.HALF_UP).toInt()
                            val month = p.end.format(AppDates.pattern("MMMM"))
                            when {
                                change == 0 -> stringResource(R.string.analytics_change_same, month)
                                cycle.spent > p.spent -> stringResource(R.string.analytics_change_more, change, month)
                                else -> stringResource(R.string.analytics_change_less, change, month)
                            }
                        },
                        primaryAction = ChartReadoutAction(seeTransactions) {
                            onOpenTransactions(
                                CycleDrillDown(currency, cycle.start, cycle.end, state.spendFilter, state.profileId)
                            )
                        }
                    )
                },
                onClear = { picked = null },
                modifier = Modifier.padding(top = Spacing.md),
            )
        }
    }
}

@Composable
private fun Figure(label: String, value: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Shrinks rather than cut a figure short: a long balance, or "under a month, from the balances known".
        Text(
            text = value,
            style = PennyWiseText.amountRow,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = PennyWiseText.autoSizeFloor,
                maxFontSize = PennyWiseText.amountRow.fontSize,
            ),
        )
    }
}

/**
 * A bar per cycle with its figure on top, labelled by the month the cycle ends in
 * (a cycle that starts in late October is November's). This one is in the heat
 * hue, the others a lighter shade of it: solid grey/primary bars were black slabs
 * under a monochrome palette. Each bar reads its figure to a screen reader.
 */
@Composable
internal fun CycleBars(
    cycles: List<CycleTotal>,
    currency: String,
    /** The picked cycle (upstream #1617): ringed; a cycle with activity selects, tapped again clears. */
    selectedStart: LocalDate? = null,
    onSelect: ((CycleTotal?) -> Unit)? = null,
) {
    val highest = cycles.maxOf { it.spent }
    val compact = CurrencyFormatter.chartFormatter(currency, cycles.map { it.spent.toDouble() })
    val barHue = chromaticOr(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.warning)
    Text(
        text = stringResource(R.string.insights_last_cycles),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = Spacing.md).semantics { heading() },
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        cycles.forEachIndexed { index, cycle ->
            val current = index == cycles.lastIndex
            val fraction = if (highest.signum() > 0) cycle.spent.toFloat() / highest.toFloat() else 0f
            val spoken = "${DateRangeUtils.formatDateRange(cycle.start, cycle.end)}: " +
                CurrencyFormatter.formatCurrency(cycle.spent, currency)
            val picked = cycle.start == selectedStart
            val select = onSelect?.takeIf { cycle.hasActivity }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (select != null) {
                            Modifier.clickable(role = Role.Button) { select(if (picked) null else cycle) }
                        } else {
                            Modifier
                        }
                    )
                    .semantics(mergeDescendants = true) {
                        contentDescription = spoken
                        selected = picked
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = compact(cycle.spent.toDouble()),
                    style = PennyWiseText.chartLabel,
                    color = if (current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = Spacing.xxs),
                )
                Box(
                    modifier = Modifier.fillMaxWidth().height(Dimensions.Component.reviewBarHeight),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(fraction.coerceAtLeast(MIN_BAR_FRACTION))
                            .then(
                                if (picked) {
                                    Modifier.border(
                                        Dimensions.Component.chartSelectionRing,
                                        MaterialTheme.colorScheme.onSurface,
                                        MaterialTheme.shapes.extraSmall,
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .background(
                                barHue.copy(alpha = if (current) 1f else PAST_CYCLE_ALPHA),
                                MaterialTheme.shapes.extraSmall,
                            ),
                    )
                }
                // The current cycle is "This cycle", as in the card's title: a month
                // name for a cycle still running read as the next month (#410).
                Text(
                    text = if (current) stringResource(R.string.insights_cycle_now) else cycle.end.format(AppDates.pattern("MMM")),
                    style = PennyWiseText.chartLabel,
                    color = if (current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Wash of the severity colour behind its icon on an insight card. */
private const val SEVERITY_TILE_ALPHA = 0.16f

@Composable
private fun SeverityHeader(severity: InsightSeverity) {
    val (icon, color) = severityStyle(severity)
    SectionHeaderV2(
        title = severityLabel(severity),
        leading = { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(Dimensions.Icon.inline)) },
    )
}

@Composable
internal fun severityLabel(severity: InsightSeverity): String = stringResource(
    when (severity) {
        InsightSeverity.ALERT -> R.string.insights_section_alert
        InsightSeverity.WARNING -> R.string.insights_section_warning
        InsightSeverity.GOOD -> R.string.insights_section_good
    }
)

@Composable
internal fun severityStyle(severity: InsightSeverity): Pair<ImageVector, Color> = when (severity) {
    InsightSeverity.ALERT -> Iconax.Danger to MaterialTheme.colorScheme.error
    InsightSeverity.WARNING -> Iconax.Danger to MaterialTheme.colorScheme.warning
    InsightSeverity.GOOD -> Icons.Rounded.CheckCircle to MaterialTheme.colorScheme.success
}

/**
 * An insight's own icon (what it is about: a budget, a card, a bill…) in its
 * severity's colour. The section header keeps the severity glyph; a column of
 * identical warning triangles under it said nothing about each row.
 */
@Composable
internal fun insightStyle(insight: Insight): Pair<ImageVector, Color> {
    val color = severityStyle(insight.severity).second
    val icon = when (insight.fact) {
        is InsightFact.BudgetOver, is InsightFact.BudgetPace, is InsightFact.BudgetsOnTrack -> Iconax.WalletMoney
        is InsightFact.CategorySpike -> Iconax.StatusUp
        is InsightFact.SavingsRate -> Iconax.FavoriteChart
        is InsightFact.LargeTransaction -> Iconax.Receipt1
        is InsightFact.PriceChange -> Iconax.Tag
        is InsightFact.CardUtilisation -> Iconax.Card
        is InsightFact.MoneyLasts -> Iconax.Clock
        is InsightFact.BillsDue -> Iconax.Calendar
    }
    return icon to color
}

/**
 * The headline alone until tapped; then why, the figures behind it, and the one
 * thing to do about it. [secondaryLabel] dismisses or brings back.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InsightCard(
    insight: Insight,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAction: (InsightAction) -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier,
    dismissed: Boolean = false,
) {
    val text = insightText(insight)
    val (icon, severityColor) = insightStyle(insight)
    // A dismissed card is muted and says so, so it can't pass for an active one.
    val color = if (dismissed) MaterialTheme.colorScheme.onSurfaceVariant else severityColor
    val stateLabel = stringResource(if (expanded) R.string.insights_collapse else R.string.insights_expand)
    GlassCard(
        modifier = modifier.fillMaxWidth().semantics { stateDescription = stateLabel },
        shape = MaterialTheme.shapes.large,
        onClick = onToggle,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.smd)) {
            // Read first, so TalkBack moving card by card hears how much each one matters.
            // The tile is the only coloured part: the severity's own tone.
            IconTile(
                icon = icon,
                containerColor = color.copy(alpha = SEVERITY_TILE_ALPHA)
                    .compositeOver(MaterialTheme.colorScheme.surfaceContainerLow),
                contentColor = color,
                size = Dimensions.Icon.list,
                glyphSize = Dimensions.Icon.inline,
                contentDescription = severityLabel(insight.severity),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = text.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (dismissed) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                )
                if (dismissed) {
                    Text(
                        text = stringResource(R.string.insights_dismissed_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimensions.Icon.inline),
            )
        }
        if (expanded) {
            text.body?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
            }
            if (text.metrics.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.smd),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    text.metrics.forEach { (label, value) -> MetricChip(label, value) }
                }
            }
            text.note?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.smd),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onSecondary, shapes = ButtonDefaults.shapes()) { Text(secondaryLabel) }
                insight.action?.let { action ->
                    FilledTonalButton(onClick = { onAction(action) }, shapes = ButtonDefaults.shapes()) {
                        Text(actionLabel(action))
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, value: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Column(Modifier.padding(horizontal = Spacing.smd, vertical = Spacing.sm)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = PennyWiseText.amountSmall,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(PennyWiseText.autoSizeFloor, PennyWiseText.amountSmall.fontSize),
            )
        }
    }
}

/** A month's name on a calendar cycle; explicit dates on any other. */
@Composable
private fun periodLabel(range: ReviewRange): String =
    if (isCalendarMonth(range.start, range.end)) range.start.format(AppDates.pattern("MMMM"))
    else DateRangeUtils.formatDateRange(range.start, range.end)

/** Heads-ups shown before "Show more". */
private const val HEADS_UP_SHOWN = 3

/** A cycle with almost nothing still shows a sliver, so it doesn't read as missing data. */
private const val MIN_BAR_FRACTION = 0.02f

/** Past cycles' bars: a lighter shade of this cycle's hue. */
private const val PAST_CYCLE_ALPHA = 0.4f
