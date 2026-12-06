package com.pennywiseai.tracker.presentation.analytics

import com.pennywiseai.tracker.ui.components.PointSpan
import com.pennywiseai.tracker.utils.AmountPrivacy
import java.time.LocalDate
import com.pennywiseai.tracker.ui.components.ClearSelectionOnBack
import com.pennywiseai.tracker.ui.components.ChartReadoutAction
import com.pennywiseai.tracker.ui.components.ChartReadout
import com.pennywiseai.tracker.ui.components.ChartSelectionReadout
import com.pennywiseai.tracker.ui.components.rememberBalanceBuckets
import com.pennywiseai.tracker.ui.components.BalanceScrubChart
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.contacts.LocalMerchantDisplay
import com.pennywiseai.tracker.data.database.entity.ProfileEntity
import com.pennywiseai.tracker.domain.model.TransactionTypeFilter
import com.pennywiseai.tracker.domain.spending.defaultTypeFilter
import com.pennywiseai.tracker.presentation.common.TimePeriod
import com.pennywiseai.tracker.presentation.common.accountOptions
import com.pennywiseai.tracker.presentation.common.filterIcon
import com.pennywiseai.tracker.presentation.common.label
import com.pennywiseai.tracker.presentation.common.shortLabel
import com.pennywiseai.tracker.ui.components.*
import com.pennywiseai.tracker.ui.components.CATEGORY_ILLUSTRATION_FRACTION
import com.pennywiseai.tracker.ui.components.CategoryTile
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.ListItemCardV2
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.pennyWiseFabContainerColor
import com.pennywiseai.tracker.ui.components.pennyWiseFabContentColor
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.effects.edgeFades
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.CategoryMapping
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.AiCommentary
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.DollarCircle
import com.pennywiseai.tracker.ui.icons.iconax.Graph
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.icons.iconax.User
import com.pennywiseai.tracker.ui.components.displayName
import com.pennywiseai.tracker.ui.components.ActiveFiltersRow
import com.pennywiseai.tracker.ui.components.ActiveFilter
import com.pennywiseai.tracker.ui.icons.iconax.Menu
import com.pennywiseai.tracker.ui.icons.iconax.Search
import com.pennywiseai.tracker.ui.icons.iconax.Shop
import com.pennywiseai.tracker.ui.icons.iconax.Status
import com.pennywiseai.tracker.ui.icons.iconax.Tag
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.theme.*
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.DateRangeUtils
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.math.BigDecimal

private enum class CategoryViewType { CHART, LIST }

/** The Transactions slice an Analytics row drills into: its group plus the view's filters. */
data class TransactionsDrillDown(
    val category: String? = null,
    val merchant: String? = null,
    val account: String? = null,
    val tag: String? = null,
    /** A [TransactionTypeFilter] name; null (all types) for Spending, which Transactions can't show. */
    /** A second tag the rows must carry as well (see [drillDownTags]). */
    val alsoTag: String? = null,
    /** A [TransactionTypeFilter] name; null for all types. */
    val type: String? = null,
    val period: String? = null,
    val currency: String? = null,
    val startDateEpochDay: Long? = null,
    val endDateEpochDay: Long? = null,
    /** Only rows written in [currency] (native mode counted one currency's own rows). */
    val currencyOnly: Boolean = false,
    /** Every currency converted to [currency], as unified mode counted the figure. */
    val unifiedCurrencyPinned: Boolean = false,
    /** The profile the figure was worked out in; null for every profile. */
    val profileId: Long? = null,
    /** Subcategories counted separately from the figure's category. */
    val excludedCategories: List<String> = emptyList()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    viewModel: AnalyticsViewModel = hiltViewModel(),
    onNavigateToChat: () -> Unit = {},
    onNavigateToTransactions: (TransactionsDrillDown) -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToCalendar: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    val transactionTypeFilter by viewModel.transactionTypeFilter.collectAsStateWithLifecycle()
    val defaultTypeFilter by viewModel.defaultTypeFilter.collectAsStateWithLifecycle()
    val selectedCurrency by viewModel.selectedCurrency.collectAsStateWithLifecycle()
    val availableCurrencies by viewModel.availableCurrencies.collectAsStateWithLifecycle()
    val customDateRange by viewModel.customDateRange.collectAsStateWithLifecycle()
    val budgetCycleStartDay by viewModel.budgetCycleStartDay.collectAsStateWithLifecycle()
    val isUnifiedMode by viewModel.isUnifiedMode.collectAsStateWithLifecycle()
    val chartType by viewModel.selectedChartType.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.categoryFilter.collectAsStateWithLifecycle()
    val selectedProfileId by viewModel.selectedProfileId.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val accountFilter by viewModel.accountFilter.collectAsStateWithLifecycle()
    val accountOptions by viewModel.accountOptions.collectAsStateWithLifecycle()
    val tagFilter by viewModel.tagFilter.collectAsStateWithLifecycle()
    val tagOptions by viewModel.tagOptions.collectAsStateWithLifecycle()
    val groupBy by viewModel.groupBy.collectAsStateWithLifecycle()
    var showDateRangePicker by rememberSaveable { mutableStateOf(false) }
    // The category whose detail sheet is open (upstream #1554), by name so it survives rotation.
    var openCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryViewType by rememberSaveable { mutableStateOf(CategoryViewType.CHART) }
    var tagViewType by rememberSaveable { mutableStateOf(CategoryViewType.CHART) }
    var showChartTypeSelector by remember { mutableStateOf(false) }
    // The profile / type / currency / category / account chips fold away behind
    // "More Filters"; the period chips above it are always visible.
    var showMoreFilters by rememberSaveable { mutableStateOf(false) }
    var showTypeMenu by remember { mutableStateOf(false) }
    var showCurrencyMenu by remember { mutableStateOf(false) }
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var showTagMenu by remember { mutableStateOf(false) }
    var showGroupByMenu by remember { mutableStateOf(false) }

    // Remember scroll position across navigation
    val listState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState()
    }

    // Cache expensive operations
    val customRangeLabel = remember(customDateRange) {
        DateRangeUtils.formatDateRange(customDateRange)
    }
    // Carry the custom range through drill-down navigation so the Transactions
    // screen (and its CSV export) shows exactly the slice being viewed here.
    val navStartEpochDay = if (selectedPeriod == TimePeriod.CUSTOM) customDateRange?.first?.toEpochDay() else null
    val navEndEpochDay = if (selectedPeriod == TimePeriod.CUSTOM) customDateRange?.second?.toEpochDay() else null
    // Drill into Transactions for one group, keeping this view's period, currency,
    // type, category, account and tag filter so the list matches the figure that was tapped.
    // A chart point names its own days (a heatmap day, a bar's month); otherwise the view's period.
    // The list opens on exactly the figure's rows: its currency (and mode) and profile (upstream #1617).
    val drillDown: (TransactionsDrillDown) -> Unit = { group ->
        val (tag, alsoTag) = drillDownTags(group.tag, tagFilter)
        val ownPeriod = group.period != null
        onNavigateToTransactions(
            group.copy(
                category = group.category ?: categoryFilter,
                account = group.account ?: accountFilter,
                tag = tag,
                alsoTag = alsoTag,
                type = transactionTypeFilter.name,
                period = if (ownPeriod) group.period else selectedPeriod.name,
                currency = selectedCurrency,
                startDateEpochDay = if (ownPeriod) group.startDateEpochDay else navStartEpochDay,
                endDateEpochDay = if (ownPeriod) group.endDateEpochDay else navEndEpochDay,
                currencyOnly = !isUnifiedMode,
                unifiedCurrencyPinned = isUnifiedMode,
                profileId = selectedProfileId
            )
        )
    }
    // A focused parent's own slice leaves out the sub-categories listed beside it (upstream #1617).
    val categoryDrillDown: (String, String?) -> TransactionsDrillDown = { category, merchant ->
        TransactionsDrillDown(
            category = category,
            merchant = merchant,
            excludedCategories = uiState.categoryFilterChildren.takeIf { category == categoryFilter }.orEmpty().toList()
        )
    }
    // The picked stretch of the trend, saved with the figures it was picked in, so another
    // period, filter, currency, profile or chart mode drops it, and so do hidden amounts.
    val trendScope = listOf(
        selectedPeriod, customDateRange, selectedCurrency, isUnifiedMode, selectedProfileId,
        transactionTypeFilter, categoryFilter, accountFilter, tagFilter, chartType
    ).joinToString("") { field -> field?.toString()?.let { "${it.length}:$it" } ?: "-1:" }
    var trendPicked by rememberSaveable { mutableStateOf<String?>(null) }
    val trendSelection = TrendSelection.decode(trendPicked, trendScope)
        ?.takeIf { !AmountPrivacy.hidden }
    LaunchedEffect(trendSelection == null) { if (trendSelection == null) trendPicked = null }
    ClearSelectionOnBack(selected = trendSelection != null) { trendPicked = null }
    // The picked period bar, the same way: saved with its scope (no chart mode), dropped when its
    // bar loses its data or goes.
    val periodScope = trendScope.substringBeforeLast(chartType.toString().let { "${it.length}:$it" })
    var periodPicked by rememberSaveable { mutableStateOf<String?>(null) }
    val periodSelection = periodPicked
        ?.takeIf { !AmountPrivacy.hidden && it.substringBeforeLast('|') == periodScope }
        ?.let { runCatching { java.time.LocalDate.parse(it.substringAfterLast('|')) }.getOrNull() }
        ?.takeIf { start -> uiState.periodHistory?.periods.orEmpty().any { it.start == start && it.hasData } }
    LaunchedEffect(periodSelection == null) { if (periodSelection == null) periodPicked = null }
    ClearSelectionOnBack(selected = periodSelection != null) { periodPicked = null }
    val primaryVisibleCurrency = availableCurrencies.firstOrNull() ?: selectedCurrency
    val hasCurrencyFilter = !isUnifiedMode &&
        availableCurrencies.size > 1 &&
        selectedCurrency.isNotBlank() &&
        !selectedCurrency.equals(primaryVisibleCurrency, ignoreCase = true)
    val hasActiveAnalyticsFilter = selectedPeriod != TimePeriod.THIS_MONTH ||
        customDateRange != null ||
        transactionTypeFilter != defaultTypeFilter ||
        categoryFilter != null ||
        accountFilter != null ||
        tagFilter != null ||
        hasCurrencyFilter
    // What the "More Filters" row counts: everything except the period, which
    // has its own always-visible chips.
    val moreFilterCount = listOf(
        selectedProfileId != null,
        transactionTypeFilter != defaultTypeFilter,
        hasCurrencyFilter,
        categoryFilter != null,
        accountFilter != null,
        tagFilter != null,
    ).count { it }

    val resetAnalyticsFilters: () -> Unit = {
        viewModel.selectPeriod(TimePeriod.THIS_MONTH)
        if (customDateRange != null) viewModel.clearCustomDateRange()
        viewModel.resetTransactionTypeFilter()
        viewModel.clearCategoryFilter()
        viewModel.setAccountFilter(null)
        viewModel.setTagFilter(null)
        if (!isUnifiedMode && primaryVisibleCurrency.isNotBlank()) {
            viewModel.selectCurrency(primaryVisibleCurrency)
        }
        showTypeMenu = false
        showCurrencyMenu = false
        showCategoryMenu = false
        showAccountMenu = false
        showTagMenu = false
    }
    // The filters "More Filters" holds, each a removable chip while it is folded.
    val activeAnalyticsFilters = buildList {
        if (transactionTypeFilter != defaultTypeFilter) {
            add(
                ActiveFilter("type", transactionTypeFilter.shortLabel(), transactionTypeFilter.filterIcon()) {
                    viewModel.resetTransactionTypeFilter()
                }
            )
        }
        categoryFilter?.let { category ->
            add(
                ActiveFilter("category", categoryLabel(category), Iconax.Category2, category = category) {
                    viewModel.clearCategoryFilter()
                }
            )
        }
        if (selectedProfileId != null) {
            val name = profiles.firstOrNull { it.id == selectedProfileId }?.displayName()
                ?: stringResource(R.string.txn_list_filter_profile)
            add(
                ActiveFilter("profile", name, Iconax.User, kind = stringResource(R.string.txn_list_filter_profile)) {
                    viewModel.selectProfile(null)
                }
            )
        }
        if (accountFilter != null) {
            val label = accountOptions.firstOrNull { it.key == accountFilter }?.label
                ?: stringResource(R.string.txn_list_filter_account)
            add(
                ActiveFilter("account", label, Iconax.Wallet3, kind = stringResource(R.string.txn_list_filter_account)) {
                    viewModel.setAccountFilter(null)
                }
            )
        }
        tagFilter?.let { tag ->
            add(
                ActiveFilter("tag", tag, Iconax.Tag, kind = stringResource(R.string.txn_list_filter_tag)) {
                    viewModel.setTagFilter(null)
                }
            )
        }
        if (hasCurrencyFilter) {
            add(
                ActiveFilter("currency", selectedCurrency, Iconax.WalletMoney) {
                    viewModel.selectCurrency(primaryVisibleCurrency)
                }
            )
        }
    }

    // Scroll behaviors for collapsible TopAppBar
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(R.string.analytics_title),
                hazeState = hazeState,
                actionContent = {
                    // Spending and upcoming-payments calendar (#1334).
                    com.pennywiseai.tracker.presentation.people.PeopleTonalActionButton(
                        onClick = onNavigateToCalendar,
                        icon = Iconax.Calendar,
                        contentDescription = stringResource(R.string.calendar_open)
                    )
                }
            )
        },
        floatingActionButton = {
            // Shows only at the end of the list, where the bottom padding leaves
            // room for it, so it never rests on a chart's latest point or a figure.
            val showFab by rememberFabStackVisible(listState, overRows = false)
            AnimatedVisibility(
                visible = showFab,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                AnalyticsOptionsFab(
                    onSearch = {
                        onNavigateToTransactions(TransactionsDrillDown())
                    },
                    onAskAi = onNavigateToChat,
                    modifier = Modifier.padding(bottom = Dimensions.Component.bottomBarHeight),
                )
            }
        }
    ) { paddingValues ->
        val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val density = LocalDensity.current
        // Where the floating nav bar's top sits, in root coordinates: the trend chart
        // is sized at rest so its x-axis ends above it instead of under it (#21).
        var restingSafeBottom by remember { mutableFloatStateOf(0f) }
        var restingChartHeight by remember { mutableStateOf<Dp?>(null) }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    restingSafeBottom = coords.boundsInRoot().bottom - with(density) {
                        (navBarInset + Dimensions.Component.bottomBarHeight + Spacing.sm).toPx()
                    }
                }
                .overScrollVertical()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(
                // No side padding on the list itself: the period chips bleed to the
                // screen edge, so every other item carries its own gutter.
                top = paddingValues.calculateTopPadding() + Spacing.md,
                // The floating nav bar sits above the system navigation bar, so the
                // last section must clear both, plus a margin, to scroll into view.
                // Extra room for the Search / Ask AI action so it never covers the last row.
                bottom = navBarInset + Dimensions.Component.bottomBarHeight + Dimensions.Component.fabScrollClearance
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            flingBehavior = rememberOverscrollFlingBehavior { listState }
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    AnalyticsPeriodChips(
                        selectedPeriod = selectedPeriod,
                        customDateRangeSelected = customDateRange != null,
                        customRangeLabel = customRangeLabel,
                        budgetCycleStartDay = budgetCycleStartDay,
                        onPeriodSelected = { period ->
                            if (period == TimePeriod.CUSTOM) {
                                // Keep the current period until the user confirms dates.
                                showDateRangePicker = true
                            } else {
                                viewModel.selectPeriod(period)
                                // Drop a leftover custom range so it no longer counts
                                // as an active filter once a preset is chosen again.
                                if (customDateRange != null) viewModel.clearCustomDateRange()
                            }
                        }
                    )
                    AnalyticsMoreFilters(
                        expanded = showMoreFilters,
                        activeCount = moreFilterCount,
                        onToggle = { showMoreFilters = !showMoreFilters }
                    ) {
                        AnalyticsFilterBar(
                            transactionTypeFilter = transactionTypeFilter,
                            defaultTypeFilter = defaultTypeFilter,
                            selectedCurrency = selectedCurrency,
                            availableCurrencies = availableCurrencies,
                            isUnifiedMode = isUnifiedMode,
                            categoryFilter = categoryFilter,
                            availableCategories = uiState.availableCategories,
                            profiles = profiles,
                            selectedProfileId = selectedProfileId,
                            accountOptions = accountOptions,
                            accountFilter = accountFilter,
                            tagOptions = tagOptions,
                            tagFilter = tagFilter,
                            showTypeMenu = showTypeMenu,
                            showCurrencyMenu = showCurrencyMenu,
                            showCategoryMenu = showCategoryMenu,
                            showProfileMenu = showProfileMenu,
                            showAccountMenu = showAccountMenu,
                            showTagMenu = showTagMenu,
                            hasActiveFilter = hasActiveAnalyticsFilter,
                            onTypeClick = { showTypeMenu = true },
                            onTypeDismiss = { showTypeMenu = false },
                            onTypeSelected = { typeFilter ->
                                viewModel.setTransactionTypeFilter(typeFilter)
                                showTypeMenu = false
                            },
                            onCurrencyClick = { showCurrencyMenu = true },
                            onCurrencyDismiss = { showCurrencyMenu = false },
                            onCurrencySelected = { currency ->
                                viewModel.selectCurrency(currency)
                                showCurrencyMenu = false
                            },
                            onCategoryClick = { showCategoryMenu = true },
                            onCategoryDismiss = { showCategoryMenu = false },
                            onCategorySelected = { category ->
                                if (category == null) {
                                    viewModel.clearCategoryFilter()
                                } else {
                                    viewModel.setCategoryFilter(category)
                                }
                                showCategoryMenu = false
                            },
                            onProfileClick = { showProfileMenu = true },
                            onProfileDismiss = { showProfileMenu = false },
                            onProfileSelected = { profileId ->
                                viewModel.selectProfile(profileId)
                                showProfileMenu = false
                            },
                            onAccountClick = { showAccountMenu = true },
                            onAccountDismiss = { showAccountMenu = false },
                            onAccountSelected = { accountKey ->
                                viewModel.setAccountFilter(accountKey)
                                showAccountMenu = false
                            },
                            onTagClick = { showTagMenu = true },
                            onTagDismiss = { showTagMenu = false },
                            onTagSelected = { tag ->
                                viewModel.setTagFilter(tag)
                                showTagMenu = false
                            },
                            onResetFilters = resetAnalyticsFilters
                        )
                    }
                    // What's in force while the filters are folded away: each removable on
                    // its own, or all at once (upstream #1592).
                    AnimatedVisibility(
                        visible = !showMoreFilters && activeAnalyticsFilters.isNotEmpty(),
                        enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top)
                    ) {
                        ActiveFiltersRow(
                            filters = activeAnalyticsFilters,
                            onClearAll = resetAnalyticsFilters,
                            modifier = Modifier.padding(top = Spacing.xs)
                        )
                    }
                }
            }

            // Analytics Summary Card
            if (uiState.totalSpending > BigDecimal.ZERO || uiState.transactionCount > 0) {
                item {
                    AnalyticsSummaryCard(
                        totalAmount = uiState.totalSpending,
                        transactionCount = uiState.transactionCount,
                        averageAmount = uiState.averageAmount,
                        topCategory = uiState.topCategory,
                        topCategoryPercentage = uiState.topCategoryPercentage,
                        currency = uiState.currency,
                        isLoading = uiState.isLoading,
                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                        forecast = uiState.forecast,
                        history = uiState.periodHistory,
                        typeFilter = uiState.typeFilter,
                        selectedPeriodStart = periodSelection,
                        onSelectPeriod = { period: PeriodSpend? ->
                            periodPicked = period?.let { "$periodScope|${it.start}" }
                            // One Analytics chart holds a selection at a time.
                            if (period != null) trendPicked = null
                        }.takeUnless { AmountPrivacy.hidden },
                        onSeePeriodTransactions = { period ->
                            drillDown(daysDrillDown(TrendSelection(period.start, period.end)))
                        }
                    )
                }
            }

            // Chart Section with Type Selector
            if (uiState.spendingTrend.size >= 2) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        AnalyticsSectionHeader(
                            title = stringResource(R.string.analytics_trends),
                            action = {
                                AnalyticsChartTypePill(
                                    chartType = chartType,
                                    onClick = { showChartTypeSelector = !showChartTypeSelector }
                                )
                            }
                        )

                        // Expandable chart type selector card
                        AnimatedVisibility(visible = showChartTypeSelector) {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = Spacing.sm),
                                shape = MaterialTheme.shapes.large,
                                contentPadding = Dimensions.Padding.none
                            ) {
                                ChartType.entries.forEach { type ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.medium)
                                            .clickable {
                                                viewModel.setChartType(type)
                                                showChartTypeSelector = false
                                            }
                                            .padding(horizontal = Spacing.md, vertical = Dimensions.Padding.listRowVertical),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = type.icon(),
                                                contentDescription = null,
                                                modifier = Modifier.size(Dimensions.Icon.inline),
                                                tint = if (chartType == type)
                                                    MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = type.fullLabel(),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (chartType == type)
                                                    MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        if (chartType == type) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(Dimensions.Icon.medium)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        AnalyticsChartModeCard(
                            chartType = chartType,
                            selectedCurrency = selectedCurrency,
                            data = uiState.spendingTrend,
                            lineSpan = uiState.spendingTrendSpan,
                            chartHeight = restingChartHeight,
                            selection = trendSelection,
                            onSelect = { picked: TrendSelection? ->
                                trendPicked = picked?.encode(trendScope)
                                if (picked != null) periodPicked = null
                            }
                                .takeUnless { AmountPrivacy.hidden },
                            onSeeTransactions = { picked -> drillDown(daysDrillDown(picked)) },
                            modifier = Modifier.onGloballyPositioned { coords ->
                                // Only while the page is at its resting top: once scrolled
                                // the size stays put, so the card doesn't resize under a finger.
                                val atRest = listState.firstVisibleItemIndex == 0 &&
                                    listState.firstVisibleItemScrollOffset == 0
                                if (atRest && restingSafeBottom > 0f) {
                                    val room = with(density) {
                                        (restingSafeBottom - coords.positionInRoot().y).toDp()
                                    }
                                    restingChartHeight = restingTrendChartHeight(room)
                                }
                            },
                        )
                    }
                }
            }

            // Group by (#422): a view choice rather than a filter, so it sits above the
            // breakdown it switches (not behind More Filters) and Clear leaves it alone.
            if (uiState.transactionCount > 0) {
                item(key = "group-by") {
                    AnalyticsGroupByRow(
                        groupBy = groupBy,
                        expanded = showGroupByMenu,
                        onClick = { showGroupByMenu = true },
                        onDismiss = { showGroupByMenu = false },
                        onSelected = { option ->
                            showGroupByMenu = false
                            viewModel.setGroupBy(option)
                        },
                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                    )
                }
            }

            // Category Breakdown Section with Pie/List toggle
            if (groupBy == AnalyticsGroupBy.CATEGORY && uiState.categoryBreakdown.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        AnalyticsSectionHeader(
                            title = stringResource(R.string.analytics_top_categories),
                            action = {
                                // Says what it switches to, not a bare list glyph.
                                TextButton(onClick = {
                                    categoryViewType = if (categoryViewType == CategoryViewType.CHART) {
                                        CategoryViewType.LIST
                                    } else {
                                        CategoryViewType.CHART
                                    }
                                }) {
                                    Icon(
                                        imageVector = if (categoryViewType == CategoryViewType.CHART)
                                            Iconax.Menu
                                        else Iconax.Status,
                                        contentDescription = null,
                                        modifier = Modifier.size(Dimensions.Icon.small)
                                    )
                                    Spacer(Modifier.width(Spacing.xs))
                                    Text(
                                        stringResource(
                                            if (categoryViewType == CategoryViewType.CHART) {
                                                R.string.analytics_view_as_list
                                            } else {
                                                R.string.analytics_view_as_chart
                                            }
                                        )
                                    )
                                }
                            }
                        )

                        // Animated content swap
                        AnimatedContent(
                            targetState = categoryViewType,
                            transitionSpec = {
                                if (targetState == CategoryViewType.CHART) {
                                    (slideInHorizontally { -it } + fadeIn()) togetherWith
                                        (slideOutHorizontally { it } + fadeOut()) using
                                        SizeTransform(clip = false)
                                } else {
                                    (slideInHorizontally { it } + fadeIn()) togetherWith
                                        (slideOutHorizontally { -it } + fadeOut()) using
                                        SizeTransform(clip = false)
                                }
                            },
                            label = "category_view_transition"
                        ) { viewType ->
                            when (viewType) {
                                // Carded like the trend chart and Cashiro's donut, so the
                                // donut no longer floats on the bare background.
                                CategoryViewType.CHART -> AnalyticsDonutCard {
                                    CategoryPieChart(
                                        categories = uiState.categoryBreakdown,
                                        currency = selectedCurrency,
                                        // The donut's own button says "View transactions": it opens them.
                                        onCategoryClick = { category ->
                                            drillDown(categoryDrillDown(category.name, null))
                                        },
                                        onCategoryDetails = { category -> openCategory = category.name }
                                    )
                                }
                                CategoryViewType.LIST -> CategoryBreakdownCard(
                                    categories = uiState.categoryBreakdown,
                                    currency = selectedCurrency,
                                    onCategoryClick = { category -> openCategory = category.name }
                                )
                            }
                        }

                        // Explain why the bars can sum above the headline total: refunds are
                        // netted in full off the total, but a category bar can't go negative (#704).
                        if (uiState.refundNettedFromTotal > BigDecimal.ZERO) {
                            Text(
                                text = stringResource(
                                    R.string.analytics_refund_note,
                                    CurrencyFormatter.formatCurrency(uiState.refundNettedFromTotal, selectedCurrency)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = Spacing.sm)
                            )
                        }
                    }
                }
            }

            // Tag Breakdown Section with Pie/List toggle
            if (groupBy == AnalyticsGroupBy.TAG && uiState.tagBreakdown.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        // Overlapping tags sum past 100%, so a donut of them would mislead:
                        // the list only, no toggle; the footnote says why (upstream #1617).
                        val tagChartAllowed = !uiState.tagsOverlap
                        AnalyticsSectionHeader(
                            title = stringResource(R.string.analytics_top_tags),
                            action = if (!tagChartAllowed) null else {
                                { IconButton(onClick = {
                                    tagViewType = if (tagViewType == CategoryViewType.CHART) {
                                        CategoryViewType.LIST
                                    } else {
                                        CategoryViewType.CHART
                                    }
                                }, shapes = IconButtonDefaults.shapes()) {
                                    Icon(
                                        imageVector = if (tagViewType == CategoryViewType.CHART)
                                            Iconax.Menu
                                        else Iconax.Status,
                                        contentDescription = stringResource(R.string.analytics_toggle_view),
                                        modifier = Modifier.size(Dimensions.Icon.medium),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                } }
                            }
                        )

                        AnimatedContent(
                            targetState = if (tagChartAllowed) tagViewType else CategoryViewType.LIST,
                            transitionSpec = {
                                if (targetState == CategoryViewType.CHART) {
                                    (slideInHorizontally { -it } + fadeIn()) togetherWith
                                        (slideOutHorizontally { it } + fadeOut()) using
                                        SizeTransform(clip = false)
                                } else {
                                    (slideInHorizontally { it } + fadeIn()) togetherWith
                                        (slideOutHorizontally { -it } + fadeOut()) using
                                        SizeTransform(clip = false)
                                }
                            },
                            label = "tag_view_transition"
                        ) { viewType ->
                            when (viewType) {
                                CategoryViewType.CHART -> AnalyticsDonutCard {
                                    TagPieChart(
                                        tags = uiState.tagBreakdown,
                                        currency = selectedCurrency,
                                        onTagClick = { tag ->
                                            if (!tag.isUntagged) drillDown(TransactionsDrillDown(tag = tag.name))
                                        }
                                    )
                                }
                                CategoryViewType.LIST -> TagBreakdownCard(
                                    tags = uiState.tagBreakdown,
                                    currency = selectedCurrency,
                                    onTagClick = { tag ->
                                        drillDown(TransactionsDrillDown(tag = tag.name))
                                    }
                                )
                            }
                        }

                        if (uiState.tagsOverlap) {
                            Text(
                                text = stringResource(R.string.analytics_tag_overlap_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = Spacing.sm)
                            )
                        }
                    }
                }
            }

            // Day-of-week breakdown: there's no Transactions filter for a weekday, so rows don't drill in.
            if (groupBy == AnalyticsGroupBy.DAY_OF_WEEK && uiState.dayOfWeekBreakdown.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        AnalyticsSectionHeader(title = stringResource(R.string.analytics_by_day_of_week))
                        val barColor = MaterialTheme.colorScheme.primary
                        TagBreakdownCard(
                            tags = uiState.dayOfWeekBreakdown,
                            currency = selectedCurrency,
                            title = null,
                            visibleItemCount = uiState.dayOfWeekBreakdown.size,
                            barColor = { barColor },
                            onTagClick = null
                        )
                    }
                }
            }

            // Top Merchants Section
            if (groupBy == AnalyticsGroupBy.MERCHANT && uiState.topMerchants.isNotEmpty()) {
                item {
                    AnalyticsSectionHeader(
                        title = stringResource(R.string.analytics_top_merchants),
                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                    )
                }

                // All Merchants with expandable list
                item {
                    AnalyticsGlassList(
                        items = uiState.topMerchants,
                        visibleItemCount = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimensions.Padding.content)
                    ) { merchant, position ->
                        MerchantListItem(
                            merchant = merchant,
                            currency = selectedCurrency,
                            position = position,
                            amountColor = analyticsAmountColor(transactionTypeFilter),
                            onClick = {
                                drillDown(TransactionsDrillDown(merchant = merchant.name))
                            }
                        )
                    }
                }
            }

            // By Account Section
            if (groupBy == AnalyticsGroupBy.ACCOUNT && uiState.accountBreakdown.isNotEmpty()) {
                item {
                    AnalyticsSectionHeader(
                        title = stringResource(R.string.analytics_by_account),
                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                    )
                }

                item {
                    AnalyticsGlassList(
                        items = uiState.accountBreakdown,
                        visibleItemCount = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimensions.Padding.content)
                    ) { account, position ->
                        AccountBreakdownListItem(
                            account = account,
                            currency = selectedCurrency,
                            position = position,
                            amountColor = analyticsAmountColor(transactionTypeFilter),
                            onClick = { drillDown(TransactionsDrillDown(account = account.key)) },
                        )
                    }
                }
            }

            // Empty state
            if (uiState.topMerchants.isEmpty() && uiState.categoryBreakdown.isEmpty() && !uiState.isLoading) {
                item {
                    Box(modifier = Modifier.padding(horizontal = Dimensions.Padding.content)) {
                        EmptyAnalyticsState(onScanSmsClick = onNavigateToHome)
                    }
                }
            }
        }
    }

    if (showDateRangePicker) {
        CustomDateRangePickerDialog(
            onDismiss = { showDateRangePicker = false },
            onConfirm = { startDate, endDate ->
                viewModel.setCustomDateRange(startDate, endDate)
                showDateRangePicker = false
            },
            initialStartDate = customDateRange?.first,
            initialEndDate = customDateRange?.second
        )
    }

    openCategory?.let { name ->
        val category = uiState.categoryBreakdown.firstOrNull { it.name == name }
        if (category == null) {
            // Gone from the breakdown (another period or filter): nothing left to detail.
            if (!uiState.isLoading) LaunchedEffect(name) { openCategory = null }
        } else {
            CategoryDetailSheet(
                category = category,
                currency = selectedCurrency,
                onMerchantClick = { merchant ->
                    openCategory = null
                    drillDown(categoryDrillDown(name, merchant))
                },
                onSeeTransactions = {
                    openCategory = null
                    drillDown(categoryDrillDown(name, null))
                },
                // Narrow the whole page to it, unless a category filter is already on.
                onFocus = if (categoryFilter == null) {
                    {
                        openCategory = null
                        viewModel.setCategoryFilter(name)
                    }
                } else {
                    null
                },
                onDismiss = { openCategory = null }
            )
        }
    }
}

/**
 * Gives every analytics chart mode the same visual boundary without changing
 * its data or interaction model.
 */
@Composable
internal fun AnalyticsChartModeCard(
    chartType: ChartType,
    selectedCurrency: String,
    data: List<BalancePoint>,
    modifier: Modifier = Modifier,
    /** Height fitted to the resting viewport by [restingTrendChartHeight]; null keeps each mode's own. */
    chartHeight: Dp? = null,
    /** The picked stretch of the trend (upstream #1617); null when nothing is picked. */
    selection: TrendSelection? = null,
    /** Null leaves the chart read-only (a render, or amounts hidden). */
    onSelect: ((TrendSelection?) -> Unit)? = null,
    onSeeTransactions: (TrendSelection) -> Unit = {},
    /** What each point stands for, as the trend was worked out; guessed from the dates when not given. */
    lineSpan: PointSpan? = null,
) {
    val span = lineSpan ?: remember(data) { trendSpan(data) }
    val days = remember(data, span) { data.takeIf { it.isNotEmpty() }?.let { trendDays(it, span) } }
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = Spacing.xs,
    ) {
        Crossfade(
            targetState = chartType,
            label = "chart_transition",
        ) { type ->
            when (type) {
                ChartType.LINE -> {
                    val buckets = rememberBalanceBuckets(data)
                    BalanceScrubChart(
                        buckets = buckets,
                        primaryCurrency = selectedCurrency,
                        selectedIndex = selection?.let { picked ->
                            buckets.indexOfFirst { it.from.toLocalDate() == picked.start }.takeIf { it >= 0 }
                        },
                        onSelect = onSelect?.let { select ->
                            { index: Int? ->
                                select(
                                    index?.let { buckets[it] }?.let { bucket ->
                                        val granularity = span.granularity()
                                        val range = days ?: return@let null
                                        TrendSelection(
                                            trendBucketDays(bucket.from.toLocalDate(), granularity, range).first,
                                            trendBucketDays(bucket.to.toLocalDate(), granularity, range).second
                                        )
                                    }
                                )
                            }
                        },
                        span = span,
                        label = stringResource(R.string.analytics_spending_trend),
                        height = (chartHeight ?: LINE_CHART_HEIGHT.dp).coerceAtMost(LINE_CHART_HEIGHT.dp),
                        modifier = Modifier.padding(Spacing.sm),
                    )
                }
                ChartType.BAR -> SpendingBarChart(
                    primaryCurrency = selectedCurrency,
                    data = data,
                    height = chartHeight?.value?.toInt()?.coerceAtMost(BAR_CHART_HEIGHT) ?: BAR_CHART_HEIGHT,
                    selectedKey = selection?.start?.atStartOfDay(),
                    onSelectBar = onSelect?.let { select ->
                        { bar: Bar?, granularity: BarGranularity ->
                            select(
                                bar?.let {
                                    val range = days ?: return@let null
                                    val (from, to) = trendBucketDays(it.key.toLocalDate(), granularity, range)
                                    TrendSelection(from, to)
                                }
                            )
                        }
                    },
                )
                ChartType.HEATMAP -> SpendingHeatmap(
                    data = data,
                    selectedDay = selection?.start?.takeIf { selection.start == selection.end },
                    onSelectDay = onSelect?.let { select -> { day: LocalDate? -> select(day?.let { TrendSelection(it, it) }) } },
                )
            }
        }
        // The readout: the picked days, what the trend counted there, and their rows.
        val seeTransactions = stringResource(R.string.chart_selection_see_transactions)
        ChartSelectionReadout(
            readout = selection?.takeIf { onSelect != null }?.let { picked ->
                val dates = if (picked.start == picked.end) {
                    picked.start.format(AppDates.dateFormatter())
                } else {
                    stringResource(
                        R.string.balance_chart_date_range,
                        picked.start.format(AppDates.dayMonthFormatter()),
                        picked.end.format(AppDates.dateFormatter())
                    )
                }
                ChartReadout(
                    label = dates,
                    amount = CurrencyFormatter.formatCurrency(trendTotal(data, picked, span), selectedCurrency),
                    primaryAction = ChartReadoutAction(seeTransactions) { onSeeTransactions(picked) }
                )
            },
            onClear = { onSelect?.invoke(null) },
            modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm),
        )
        // The trend runs to today at most (never into the future), so say where
        // it stops instead of leaving the empty right-hand side unexplained.
        data.lastOrNull()?.let { last ->
            Text(
                text = stringResource(
                    R.string.analytics_trend_through,
                    last.timestamp.format(AppDates.dayMonthFormatter()),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = Spacing.md, bottom = Spacing.sm),
            )
        }
    }
}

private const val LINE_CHART_HEIGHT = 280
private const val BAR_CHART_HEIGHT = 220

/** The trend chart never shrinks below this to fit; a short phone scrolls to see the rest. */
private val MIN_RESTING_CHART_HEIGHT = 160.dp

/** The chart card's padding and "Through ..." footer, around the chart itself. */
private val CHART_CARD_CHROME = 40.dp

/**
 * The trend chart's height when the card's top has [room] above the floating nav
 * bar with the page at rest: as tall as fits, so its x-axis labels are never under
 * the bar (#21), between [MIN_RESTING_CHART_HEIGHT] and the mode's own height.
 */
internal fun restingTrendChartHeight(room: Dp): Dp =
    (room - CHART_CARD_CHROME).coerceIn(MIN_RESTING_CHART_HEIGHT, LINE_CHART_HEIGHT.dp)

/** The card surface behind a category / tag donut and its legend. */
@Composable
private fun AnalyticsDonutCard(content: @Composable () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = Spacing.sm,
    ) {
        content()
    }
}

/**
 * The profile / type / currency / category / account / tag chips (plus "Clear"),
 * shown when "More Filters" is expanded. The period has its own chip row above.
 */
@Composable
private fun AnalyticsFilterBar(
    transactionTypeFilter: TransactionTypeFilter,
    defaultTypeFilter: TransactionTypeFilter,
    selectedCurrency: String,
    availableCurrencies: List<String>,
    isUnifiedMode: Boolean,
    categoryFilter: String?,
    availableCategories: List<String>,
    profiles: List<ProfileEntity>,
    selectedProfileId: Long?,
    accountOptions: List<com.pennywiseai.tracker.presentation.common.AccountOption>,
    accountFilter: String?,
    tagOptions: List<String>,
    tagFilter: String?,
    showTypeMenu: Boolean,
    showCurrencyMenu: Boolean,
    showCategoryMenu: Boolean,
    showProfileMenu: Boolean,
    showAccountMenu: Boolean,
    showTagMenu: Boolean,
    hasActiveFilter: Boolean,
    onTypeClick: () -> Unit,
    onTypeDismiss: () -> Unit,
    onTypeSelected: (TransactionTypeFilter) -> Unit,
    onCurrencyClick: () -> Unit,
    onCurrencyDismiss: () -> Unit,
    onCurrencySelected: (String) -> Unit,
    onCategoryClick: () -> Unit,
    onCategoryDismiss: () -> Unit,
    onCategorySelected: (String?) -> Unit,
    onProfileClick: () -> Unit,
    onProfileDismiss: () -> Unit,
    onProfileSelected: (Long?) -> Unit,
    onAccountClick: () -> Unit,
    onAccountDismiss: () -> Unit,
    onAccountSelected: (String?) -> Unit,
    onTagClick: () -> Unit,
    onTagDismiss: () -> Unit,
    onTagSelected: (String?) -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state = rememberLazyListState()
    LazyRow(
        state = state,
        modifier = modifier
            .fillMaxWidth()
            .edgeFades(Spacing.xl, start = state.canScrollBackward, end = state.canScrollForward),
        // Bleeds to the screen edge like the period chips above it.
        contentPadding = PaddingValues(horizontal = Dimensions.Padding.content),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        if (hasActiveFilter) {
            item {
                AssistChip(
                    onClick = onResetFilters,
                    label = { Text(stringResource(R.string.analytics_filter_clear)) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(Dimensions.Icon.small)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        labelColor = MaterialTheme.colorScheme.error,
                        leadingIconContentColor = MaterialTheme.colorScheme.error
                    )
                )
            }
        }

        if (profiles.isNotEmpty()) {
            item {
                val selectedProfileLabel = profiles.find { it.id == selectedProfileId }?.displayName()
                Box {
                    ExpressiveFilterChip(
                        colors = analyticsFilterChipColors(),
                        border = analyticsFilterChipBorder(selected = selectedProfileId != null),
                        selected = selectedProfileId != null,
                        text = selectedProfileLabel ?: stringResource(R.string.analytics_filter_all_profiles),
                        icon = profileFilterIcon(profiles, selectedProfileId),
                        onClick = onProfileClick
                    )

                    ProfileFilterDropdown(
                        expanded = showProfileMenu,
                        profiles = profiles,
                        selectedProfileId = selectedProfileId,
                        onProfileSelected = onProfileSelected,
                        onDismiss = onProfileDismiss
                    )
                }
            }
        }

        item {
            Box {
                ExpressiveFilterChip(
                    colors = analyticsFilterChipColors(),
                    border = analyticsFilterChipBorder(
                        selected = transactionTypeFilter != defaultTypeFilter
                    ),
                    selected = transactionTypeFilter != defaultTypeFilter,
                    text = transactionTypeFilter.shortLabel(),
                    icon = transactionTypeFilter.filterIcon(),
                    onClick = onTypeClick
                )

                PennyWiseDropdownMenu(
                    expanded = showTypeMenu,
                    onDismissRequest = onTypeDismiss
                ) {
                    TransactionTypeFilter.entries.forEachIndexed { index, typeFilter ->
                        SelectableDropdownMenuItem(
                            selected = transactionTypeFilter == typeFilter,
                            text = { Text(typeFilter.label) },
                            shapes = MenuDefaults.itemShape(index, TransactionTypeFilter.entries.size),
                            colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                            leadingIcon = { Icon(typeFilter.filterIcon(), contentDescription = null) },
                            selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = { onTypeSelected(typeFilter) }
                        )
                    }
                }
            }
        }

        if (availableCurrencies.size > 1 && !isUnifiedMode) {
            item {
                Box {
                    ExpressiveFilterChip(
                        colors = analyticsFilterChipColors(),
                        border = analyticsFilterChipBorder(
                            selected = selectedCurrency != availableCurrencies.firstOrNull()
                        ),
                        selected = selectedCurrency != availableCurrencies.firstOrNull(),
                        text = selectedCurrency.ifBlank { stringResource(R.string.analytics_filter_currency) },
                        icon = Iconax.DollarCircle,
                        onClick = onCurrencyClick
                    )

                    PennyWiseDropdownMenu(
                        expanded = showCurrencyMenu,
                        onDismissRequest = onCurrencyDismiss
                    ) {
                        availableCurrencies.forEachIndexed { index, currency ->
                            SelectableDropdownMenuItem(
                                selected = selectedCurrency == currency,
                                text = { Text(currency) },
                                shapes = MenuDefaults.itemShape(index, availableCurrencies.size),
                                colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                                selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                                onClick = { onCurrencySelected(currency) }
                            )
                        }
                    }
                }
            }
        }

        if (availableCategories.isNotEmpty() || categoryFilter != null) {
            item {
                Box {
                    ExpressiveFilterChip(
                        colors = analyticsFilterChipColors(),
                        border = analyticsFilterChipBorder(selected = categoryFilter != null),
                        selected = categoryFilter != null,
                        text = categoryFilter?.let { categoryLabel(it) } ?: stringResource(R.string.analytics_filter_category),
                        icon = Iconax.Category2,
                        onClick = onCategoryClick
                    )

                    PennyWiseDropdownMenu(
                        expanded = showCategoryMenu,
                        onDismissRequest = onCategoryDismiss
                    ) {
                        SelectableDropdownMenuItem(
                            selected = categoryFilter == null,
                            text = { Text(stringResource(R.string.analytics_filter_all_categories)) },
                            shapes = MenuDefaults.itemShape(0, availableCategories.size + 1),
                            colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                            leadingIcon = { Icon(Iconax.Category2, contentDescription = null) },
                            selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = { onCategorySelected(null) }
                        )

                        availableCategories.forEachIndexed { index, category ->
                            SelectableDropdownMenuItem(
                                selected = categoryFilter == category,
                                text = {
                                    Text(
                                        categoryLabel(category),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shapes = MenuDefaults.itemShape(index + 1, availableCategories.size + 1),
                                colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                                leadingIcon = {
                                    CategoryIcon(
                                        category = category,
                                        size = Dimensions.Icon.small
                                    )
                                },
                                selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                                onClick = { onCategorySelected(category) }
                            )
                        }
                    }
                }
            }
        }

        if (accountOptions.isNotEmpty()) {
            item {
                val selectedAccountLabel =
                    accountOptions.firstOrNull { it.key == accountFilter }?.label
                Box {
                    ExpressiveFilterChip(
                        colors = analyticsFilterChipColors(),
                        border = analyticsFilterChipBorder(selected = accountFilter != null),
                        selected = accountFilter != null,
                        text = selectedAccountLabel ?: stringResource(R.string.analytics_filter_account),
                        icon = Iconax.Wallet3,
                        onClick = onAccountClick
                    )

                    PennyWiseDropdownMenu(
                        expanded = showAccountMenu,
                        onDismissRequest = onAccountDismiss
                    ) {
                        SelectableDropdownMenuItem(
                            selected = accountFilter == null,
                            text = { Text(stringResource(R.string.analytics_filter_all_accounts)) },
                            shapes = MenuDefaults.itemShape(0, accountOptions.size + 1),
                            colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                            leadingIcon = { Icon(Iconax.Wallet3, contentDescription = null) },
                            selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = { onAccountSelected(null) }
                        )
                        accountOptions.forEachIndexed { index, option ->
                            SelectableDropdownMenuItem(
                                selected = accountFilter == option.key,
                                text = {
                                    Text(
                                        option.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shapes = MenuDefaults.itemShape(index + 1, accountOptions.size + 1),
                                colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                                leadingIcon = { Icon(Iconax.Wallet3, contentDescription = null) },
                                selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                                onClick = { onAccountSelected(option.key) }
                            )
                        }
                    }
                }
            }
        }

        // Hidden while the user has no tags.
        if (tagOptions.isNotEmpty()) {
            item {
                Box {
                    ExpressiveFilterChip(
                        colors = analyticsFilterChipColors(),
                        border = analyticsFilterChipBorder(selected = tagFilter != null),
                        selected = tagFilter != null,
                        text = tagFilter ?: stringResource(R.string.analytics_filter_tag),
                        icon = Iconax.Tag,
                        onClick = onTagClick
                    )

                    PennyWiseDropdownMenu(
                        expanded = showTagMenu,
                        onDismissRequest = onTagDismiss
                    ) {
                        SelectableDropdownMenuItem(
                            selected = tagFilter == null,
                            text = { Text(stringResource(R.string.analytics_filter_all_tags)) },
                            shapes = MenuDefaults.itemShape(0, tagOptions.size + 1),
                            colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                            leadingIcon = { Icon(Iconax.Tag, contentDescription = null) },
                            selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = { onTagSelected(null) }
                        )
                        tagOptions.forEachIndexed { index, tag ->
                            SelectableDropdownMenuItem(
                                selected = tagFilter == tag,
                                text = { Text(tag, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                shapes = MenuDefaults.itemShape(index + 1, tagOptions.size + 1),
                                colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                                leadingIcon = { Icon(Iconax.Tag, contentDescription = null) },
                                selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                                onClick = { onTagSelected(tag) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun analyticsFilterChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    labelColor = MaterialTheme.colorScheme.onSurface,
    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedTrailingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
)

@Composable
private fun analyticsFilterChipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
    selected = selected,
    enabled = true,
    borderWidth = Dimensions.Elevation.none,
    selectedBorderWidth = Dimensions.Elevation.none
)

@Composable
private fun CategoryListItem(
    category: CategoryData,
    currency: String
) {
    val categoryInfo = CategoryMapping.categories[category.name]
        ?: CategoryMapping.categories["Others"]!!

    ListItemCardV2(
        leadingContent = {
            // The shared category tile, at the merchant rows' size.
            CategoryTile(color = CategoryMapping.colorFor(category.name), size = Dimensions.Icon.avatarLarge) {
                CategoryIcon(
                    category = category.name,
                    size = Dimensions.Icon.avatarLarge * CATEGORY_ILLUSTRATION_FRACTION
                )
            }
        },
        title = categoryLabel(category.name),
        subtitle = pluralStringResource(
            R.plurals.analytics_transaction_count,
            category.transactionCount,
            category.transactionCount
        ),
        amount = CurrencyFormatter.formatCurrency(category.amount, currency),
        trailingContent = {
            Text(
                text = formatDonutShare(category.percentage / 100f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    )
}

@Composable
private fun MerchantListItem(
    merchant: MerchantData,
    currency: String,
    position: ListItemPosition,
    amountColor: Color,
    onClick: () -> Unit = {}
) {
    val subtitle = pluralStringResource(
        if (merchant.isSubscription) R.plurals.analytics_transaction_count_subscription
        else R.plurals.analytics_transaction_count,
        merchant.transactionCount,
        merchant.transactionCount
    )

    // Brand icon stays keyed on the raw merchant; only the label uses the alias (#583).
    val merchantDisplay = LocalMerchantDisplay.current

    AnalyticsGlassRow(
        position = position,
        leadingContent = {
            BrandIcon(
                merchantName = merchant.name,
                size = Dimensions.Icon.avatarLarge,
                showBackground = true
            )
        },
        title = merchantDisplay(merchant.name) ?: merchant.name,
        subtitle = subtitle,
        amount = CurrencyFormatter.formatCurrency(merchant.amount, currency),
        amountColor = amountColor,
        onClick = onClick
    )
}

@Composable
private fun AccountBreakdownListItem(
    account: AccountBreakdownData,
    currency: String,
    position: ListItemPosition,
    amountColor: Color,
    onClick: () -> Unit
) {
    AnalyticsGlassRow(
        position = position,
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(Dimensions.Icon.avatar)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Iconax.Wallet3,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(Dimensions.Icon.medium)
                )
            }
        },
        title = account.label,
        subtitle = pluralStringResource(
            R.plurals.analytics_transaction_count,
            account.transactionCount,
            account.transactionCount
        ),
        amount = CurrencyFormatter.formatCurrency(account.amount, currency),
        amountColor = amountColor,
        supporting = formatDonutShare(account.percentage / 100f),
        onClick = onClick
    )
}

@Composable
private fun EmptyAnalyticsState(
    onScanSmsClick: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Dimensions.Padding.content),
        contentAlignment = Alignment.Center
    ) {
        PennyWiseEmptyState(
            icon = Iconax.Graph,
            headline = stringResource(R.string.analytics_empty_headline),
            description = stringResource(R.string.analytics_empty_description),
            actionLabel = stringResource(R.string.analytics_empty_action),
            onAction = onScanSmsClick
        )
    }
}

/**
 * Cashiro's Analytics action: a labelled "Search and AI" button that opens a small
 * menu with Search (the transaction list) and Ask AI (the Chat tab). A bare "⋯"
 * round button didn't say what it held.
 */
@Composable
private fun AnalyticsOptionsFab(
    onSearch: () -> Unit,
    onAskAi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        ExtendedFloatingActionButton(
            onClick = { expanded = true },
            icon = { Icon(imageVector = Iconax.Search, contentDescription = null) },
            text = { Text(stringResource(R.string.analytics_fab_options)) },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = pennyWiseFabContainerColor,
            contentColor = pennyWiseFabContentColor,
        )
        PennyWiseDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.analytics_fab_search)) },
                leadingIcon = { Icon(Iconax.Search, contentDescription = null) },
                onClick = {
                    expanded = false
                    onSearch()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.analytics_fab_ask_ai)) },
                leadingIcon = { Icon(Iconax.AiCommentary, contentDescription = null) },
                onClick = {
                    expanded = false
                    onAskAi()
                },
            )
        }
    }
}

/** "Group by" chip with its menu (#422), in the analytics filter-chip style. */
@Composable
private fun AnalyticsGroupByRow(
    groupBy: AnalyticsGroupBy,
    expanded: Boolean,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    onSelected: (AnalyticsGroupBy) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        // Named, so the chip doesn't float unexplained above the breakdown.
        Text(
            text = stringResource(R.string.analytics_breakdown_by),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.sm)
        )
        Box {
            ExpressiveFilterChip(
                colors = analyticsFilterChipColors(),
                border = analyticsFilterChipBorder(selected = groupBy != AnalyticsGroupBy.CATEGORY),
                selected = groupBy != AnalyticsGroupBy.CATEGORY,
                text = groupBy.label(),
                icon = groupBy.icon(),
                onClick = onClick
            )
            PennyWiseDropdownMenu(
                expanded = expanded,
                onDismissRequest = onDismiss
            ) {
                AnalyticsGroupBy.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label()) },
                        leadingIcon = {
                            Icon(
                                if (groupBy == option) Icons.Rounded.Check else option.icon(),
                                contentDescription = null
                            )
                        },
                        onClick = { onSelected(option) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyticsGroupBy.label(): String = stringResource(
    when (this) {
        AnalyticsGroupBy.CATEGORY -> R.string.analytics_group_by_category
        AnalyticsGroupBy.MERCHANT -> R.string.analytics_group_by_merchant
        AnalyticsGroupBy.ACCOUNT -> R.string.analytics_group_by_account
        AnalyticsGroupBy.TAG -> R.string.analytics_group_by_tag
        AnalyticsGroupBy.DAY_OF_WEEK -> R.string.analytics_group_by_day_of_week
    }
)

private fun AnalyticsGroupBy.icon() = when (this) {
    AnalyticsGroupBy.CATEGORY -> Iconax.Category2
    AnalyticsGroupBy.MERCHANT -> Iconax.Shop
    AnalyticsGroupBy.ACCOUNT -> Iconax.Wallet3
    AnalyticsGroupBy.TAG -> Iconax.Tag
    AnalyticsGroupBy.DAY_OF_WEEK -> Iconax.Calendar
}
