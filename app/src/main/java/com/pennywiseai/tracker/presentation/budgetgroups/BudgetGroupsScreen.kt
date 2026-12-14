package com.pennywiseai.tracker.presentation.budgetgroups

import androidx.compose.runtime.key
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.ui.components.ClearSelectionOnBack
import com.pennywiseai.tracker.ui.components.ScrubLineChart
import com.pennywiseai.shared.domain.money.MinorUnits
import com.pennywiseai.tracker.widget.WidgetPinning
import com.pennywiseai.tracker.ui.icons.iconax.Grid2
import com.pennywiseai.tracker.ui.components.celebration.Celebration
import com.pennywiseai.tracker.presentation.people.PeopleTonalActionButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.presentation.plan.PlanHost
import com.pennywiseai.tracker.presentation.plan.PlanSwitcher
import com.pennywiseai.tracker.data.repository.BudgetGroupSpending
import com.pennywiseai.tracker.presentation.accounts.AccountMenuItem
import com.pennywiseai.tracker.ui.components.CategoryIcon
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.components.cards.BudgetCardCaption
import com.pennywiseai.tracker.ui.components.cards.BudgetCardTitle
import com.pennywiseai.tracker.ui.components.cards.BudgetHeroFigures
import com.pennywiseai.tracker.ui.components.cards.BudgetProgressTrack
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.MissingRateLine
import com.pennywiseai.tracker.ui.components.cards.PaceInfo
import com.pennywiseai.tracker.ui.components.cards.RolloverLine
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.cards.budgetBarColor
import com.pennywiseai.tracker.ui.components.cards.budgetColorWash
import com.pennywiseai.tracker.ui.components.cards.budgetRenewalText
import com.pennywiseai.tracker.ui.components.cards.budgetStatusColor
import com.pennywiseai.tracker.ui.components.cards.limitNeedsRate
import com.pennywiseai.tracker.ui.components.cards.paceInfoToggle
import com.pennywiseai.tracker.ui.components.pennyWiseFabContainerColor
import com.pennywiseai.tracker.ui.components.pennyWiseFabContentColor
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.components.toColorOr
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.CategoryMapping
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.History
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Magicpen
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.theme.*
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import ir.ehsannarmani.compose_charts.LineChart
import ir.ehsannarmani.compose_charts.models.*
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import com.pennywiseai.tracker.ui.icons.iconax.History as IconaxHistory

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BudgetGroupsScreen(
    viewModel: BudgetGroupsViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateToGroupEdit: (Long) -> Unit = {},
    onNavigateToHistory: (Long, Int, Int) -> Unit = { _, _, _ -> },
    onNavigateToDetail: (Long, Int, Int) -> Unit = { _, _, _ -> },
    onNavigateToCategory: (BudgetCategoryRows) -> Unit = {},
    onNavigateToGoal: (Long) -> Unit = {},
    onNavigateToGoalEdit: (Long) -> Unit = {},
    onNavigateToExchangeRates: () -> Unit = {},
    createGoalOnOpen: Boolean = false,
    /** The budget a Home row was tapped on: scrolled to and its breakdown opened, once. */
    focusBudgetId: Long? = null,
    /** Set when this is Plan's Budgets section: Plan's title and switch, and Goals are a section of their own. */
    planHost: PlanHost? = null,
) {
    // What heads the budgets: Plan's switch, or the goals (#914) on the standalone screen.
    val header: @Composable () -> Unit = {
        if (planHost != null) {
            PlanSwitcher(planHost)
        } else {
            com.pennywiseai.tracker.presentation.goals.GoalsSection(
                onOpenGoal = onNavigateToGoal,
                onCreateGoal = { onNavigateToGoalEdit(-1L) },
                createOnOpen = createGoalOnOpen
            )
        }
    }
    val uiState by viewModel.uiState.collectAsState()
    val underBudgetState by viewModel.underBudget.collectAsState()
    val celebrate by viewModel.celebrate.collectAsState()
    // A new day (on resume, or at midnight while open) moves days left on, as Home does,
    // and ends the under-budget card's week on time.
    val day = com.pennywiseai.tracker.presentation.common.rememberToday()
    LaunchedEffect(day) { viewModel.refreshDate() }

    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    // Hoisted so the New Budget button can follow the list's scrolling.
    val groupsListState = rememberLazyListState()
    val emptyScrollState = rememberScrollState()
    val listFabVisible by rememberFabStackVisible(groupsListState)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(if (planHost != null) R.string.nav_plan else R.string.budgets_title),
                hasBackButton = true,
                navigationContent = {
                    TonalNavigationButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.budgets_back)
                    )
                },
                actionContent = { if (uiState.hasGroups) PinBudgetWidgetMenu() },
                hazeState = hazeState
            )
        },
        floatingActionButton = {
            // As in Cashiro: the empty state offers the smart-defaults shortcut,
            // the FAB is the one place to add a budget. It hides while scrolling down
            // (see rememberFabStackVisible). The label is the action ("New Budget"), so the
            // icon is decorative.
            val newBudgetLabel = stringResource(R.string.budget_edit_title_new)
            AnimatedVisibility(
                // The empty state carries its own two actions; a third (this FAB) competed with them.
                visible = !uiState.isLoading && uiState.hasGroups && listFabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { onNavigateToGroupEdit(-1L) },
                    // The label Text reached the accessibility tree empty, so
                    // name the button explicitly for TalkBack.
                    modifier = Modifier.semantics { contentDescription = newBudgetLabel },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(newBudgetLabel) },
                    shape = MaterialTheme.shapes.extraLarge,
                    containerColor = pennyWiseFabContainerColor,
                    contentColor = pennyWiseFabContentColor
                )
            }
        }
    ) { paddingValues ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
            return@Scaffold
        }

        if (!uiState.hasGroups) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(top = paddingValues.calculateTopPadding() + Dimensions.Padding.content)
            ) {
                // The empty state scrolls itself and takes the rest of the height,
                // so Goals (#914) sit above it without an outer scroll.
                Box(
                    Modifier.padding(
                        start = Dimensions.Padding.content,
                        end = Dimensions.Padding.content,
                        bottom = Dimensions.Padding.content
                    )
                ) { header() }
                if (planHost == null) BudgetsHeader(Modifier.padding(horizontal = Dimensions.Padding.content))
                MonthSelector(
                    year = uiState.selectedYear,
                    month = uiState.selectedMonth,
                    isCurrentMonth = uiState.selectedYear == java.time.LocalDate.now().year &&
                        uiState.selectedMonth == java.time.LocalDate.now().monthValue,
                    onPrevious = { viewModel.selectPreviousMonth() },
                    onNext = { viewModel.selectNextMonth() }
                )
                EmptyBudgetState(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    scrollState = emptyScrollState,
                    onSmartDefaults = { viewModel.runSmartDefaults() },
                    onCreateNew = { onNavigateToGroupEdit(-1L) }
                )
            }
        } else {
            BudgetGroupsContent(
                modifier = Modifier.hazeSource(hazeState).background(MaterialTheme.colorScheme.background),
                topPadding = paddingValues.calculateTopPadding(),
                bottomPadding = paddingValues.calculateBottomPadding(),
                listState = groupsListState,
                uiState = uiState,
                header = header,
                underBudget = underBudgetState.win,
                underBudgetReady = underBudgetState.ready,
                focusBudgetId = focusBudgetId,
                onUnderBudgetShown = viewModel::onUnderBudgetShown,
                onDismissUnderBudget = viewModel::dismissUnderBudget,
                inPlan = planHost != null,
                onPreviousMonth = { viewModel.selectPreviousMonth() },
                onNextMonth = { viewModel.selectNextMonth() },
                onGroupClick = { groupId -> onNavigateToGroupEdit(groupId) },
                onDeleteGroup = { groupId -> viewModel.deleteGroup(groupId) },
                onMoveGroupUp = { groupId -> viewModel.moveGroupUp(groupId) },
                onMoveGroupDown = { groupId -> viewModel.moveGroupDown(groupId) },
                onNavigateToHistory = { groupId ->
                    onNavigateToHistory(groupId, uiState.selectedYear, uiState.selectedMonth)
                },
                onNavigateToDetail = { groupId ->
                    onNavigateToDetail(groupId, uiState.selectedYear, uiState.selectedMonth)
                },
                onCategoryClick = { spending, category ->
                    onNavigateToCategory(
                        spending.categoryRows(category, uiState.summary?.currency ?: uiState.currency, uiState.isUnifiedMode)
                    )
                },
                onAddRate = onNavigateToExchangeRates
            )
        }
        // Scaffold content stacks like a Box: this draws over the list.
        Celebration(play = celebrate, onFinished = viewModel::onCelebrated)
    }
}

/** "Add to home screen" for the Budget overview widget, where the launcher can pin one. */
@Composable
private fun PinBudgetWidgetMenu() {
    val context = LocalContext.current
    if (!remember { WidgetPinning.isSupported(context) }) return
    var open by remember { mutableStateOf(false) }
    Box {
        PeopleTonalActionButton(
            onClick = { open = true },
            icon = Icons.Rounded.MoreVert,
            contentDescription = stringResource(R.string.budgets_more_options),
        )
        PennyWiseDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.widget_add_to_home_screen)) },
                leadingIcon = { Icon(Iconax.Grid2, contentDescription = null) },
                onClick = { open = false; WidgetPinning.pinBudgetWidget(context) },
            )
        }
    }
}

/**
 * Cashiro's empty state: no card, just a centred icon, headline, one line of
 * explanation and the actions, sitting in the middle of the free space. The
 * block is lifted by the FAB's clearance so it centres on the visible area
 * rather than hiding a dead band above it, and it scrolls when a large font
 * makes it taller than the screen.
 */
@Composable
internal fun EmptyBudgetState(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    onSmartDefaults: () -> Unit,
    onCreateNew: () -> Unit
) {
    BoxWithConstraints(modifier = modifier) {
        val minHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .heightIn(min = minHeight)
                .padding(
                    start = Dimensions.Padding.empty,
                    end = Dimensions.Padding.empty,
                    top = Spacing.lg,
                    bottom = Dimensions.Component.fabScrollClearance
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(Dimensions.Icon.emptyStateContainer)
                    .background(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Iconax.WalletMoney,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.emptyStateGlyph),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            Spacer(modifier = Modifier.height(Spacing.md))

            Text(
                text = stringResource(R.string.budgets_setup_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(Spacing.xs))

            Text(
                text = stringResource(R.string.budgets_setup_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = EMPTY_STATE_TEXT_MAX_WIDTH)
            )

            Spacer(modifier = Modifier.height(Spacing.lg))

            Button(
                onClick = onSmartDefaults,
                colors = pennyWiseWideButtonColors(),
                modifier = Modifier.defaultMinSize(minHeight = Dimensions.Component.minTouchTarget)
            ) {
                Icon(
                    Iconax.Magicpen,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.small)
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(stringResource(R.string.budgets_setup_smart_defaults))
            }

            Spacer(modifier = Modifier.height(Spacing.sm))

            // A real button, not bare text: it is the other way in, so it reads as
            // one, with its own glyph, a step quieter than the tonal button above.
            OutlinedButton(
                onClick = onCreateNew,
                modifier = Modifier.defaultMinSize(minHeight = Dimensions.Component.minTouchTarget)
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.small)
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(stringResource(R.string.budgets_setup_custom))
            }
        }
    }
}

/** About a second of frames to follow a focused budget while its breakdown opens. */
private const val FOCUS_SETTLE_FRAMES = 60

/** Keeps the centred explanation from wrapping into an awkward wide block. */
private val EMPTY_STATE_TEXT_MAX_WIDTH = 280.dp

@Composable
private fun BudgetGroupsContent(
    modifier: Modifier = Modifier,
    topPadding: Dp = Spacing.none,
    bottomPadding: Dp = Spacing.none,
    listState: LazyListState = rememberLazyListState(),
    uiState: BudgetGroupsUiState,
    header: @Composable () -> Unit = {},
    inPlan: Boolean = false,
    underBudget: MonthUnderBudget? = null,
    underBudgetReady: Boolean = true,
    focusBudgetId: Long? = null,
    onUnderBudgetShown: (MonthUnderBudget) -> Unit = {},
    onDismissUnderBudget: (MonthUnderBudget) -> Unit = {},
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onGroupClick: (Long) -> Unit,
    onDeleteGroup: (Long) -> Unit,
    onMoveGroupUp: (Long) -> Unit,
    onMoveGroupDown: (Long) -> Unit,
    onNavigateToHistory: (Long) -> Unit,
    onNavigateToDetail: (Long) -> Unit,
    onCategoryClick: (BudgetGroupSpending, String) -> Unit,
    onAddRate: () -> Unit = {}
) {
    val summary = uiState.summary ?: return
    val isCurrentMonth = YearMonth.of(uiState.selectedYear, uiState.selectedMonth) == YearMonth.now()
    val groupCount = summary.groups.size
    var deleteGroupId by remember { mutableStateOf<Long?>(null) }
    var deleteGroupName by remember { mutableStateOf("") }

    var hasAnimated by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { Spacing.xl.roundToPx() }

    LaunchedEffect(Unit) {
        if (!hasAnimated) {
            delay(350)
            hasAnimated = true
        }
    }

    val lazyListState = listState

    // Opened on one budget (a Home row): scroll to it and open its breakdown, once the list
    // is in. Saveable, so a rotation or a refreshed list doesn't do it again (upstream #1500).
    var focusPending by rememberSaveable { mutableStateOf(focusBudgetId != null) }
    var expandBudgetId by remember { mutableStateOf<Long?>(null) }
    val win = underBudget?.takeIf { isCurrentMonth }
    // The win card is an optional header: wait for its decision, so a late card can't
    // shift the deep link onto the row above.
    val headerSettled = !isCurrentMonth || underBudgetReady
    LaunchedEffect(headerSettled, win != null, summary.groups.size) {
        if (!focusPending || !headerSettled || focusBudgetId == null) return@LaunchedEffect
        val index = budgetFocusIndex(
            focusBudgetId = focusBudgetId,
            hasBudgetsTitle = !inPlan,
            hasWin = win != null,
            budgetIds = summary.groups.map { it.group.budget.id },
        ) ?: run {
            focusPending = false
            return@LaunchedEffect
        }
        expandBudgetId = focusBudgetId
        snapshotFlow { lazyListState.layoutInfo }.first { info -> info.totalItemsCount > index }
        // Near the end the list can't put it at the top until its breakdown has opened,
        // so follow it for about a second while it animates in.
        for (frame in 0 until FOCUS_SETTLE_FRAMES) {
            lazyListState.scrollToItem(index)
            if (lazyListState.firstVisibleItemIndex == index && expandBudgetId == null) break
            withFrameNanos { }
        }
        // Spent only once it's on screen, so a rotation midway still lands on it.
        focusPending = false
    }
    LazyColumn(
        state = lazyListState,
        modifier = modifier.fillMaxSize().overScrollVertical(),
        contentPadding = PaddingValues(
            start = Dimensions.Padding.content,
            end = Dimensions.Padding.content,
            top = Dimensions.Padding.content + topPadding,
            // Lets the last card scroll clear of the New Budget FAB.
            bottom = bottomPadding + Dimensions.Component.fabScrollClearance + Spacing.md
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        flingBehavior = rememberOverscrollFlingBehavior { lazyListState }
    ) {
        // Goals (#914) sit above the spending budgets; they aren't month-based. In Plan,
        // its switch sits there instead.
        item(key = "header") { header() }

        // Names the month switcher as the budgets' own, so the goals above don't
        // read as scoped to the month.
        if (!inPlan) item(key = "budgets_header") { BudgetsHeader() }

        // Last month's win belongs to this month's page only.
        underBudget?.takeIf { isCurrentMonth }?.let { w ->
            item(key = "under-budget") {
                LaunchedEffect(w.key) { onUnderBudgetShown(w) }
                MonthUnderBudgetCard(win = w, onDismiss = { onDismissUnderBudget(w) }, modifier = Modifier.animateItem())
            }
        }

        // Month Selector
        item(key = "month") {
            val visible = remember { mutableStateOf(hasAnimated) }
            LaunchedEffect(Unit) {
                if (!hasAnimated) { delay(0); visible.value = true }
            }
            AnimatedVisibility(
                visible = visible.value,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + slideInVertically(
                    initialOffsetY = { slideOffsetPx },
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                )
            ) {
                MonthSelector(
                    year = uiState.selectedYear,
                    month = uiState.selectedMonth,
                    isCurrentMonth = isCurrentMonth,
                    onPrevious = onPreviousMonth,
                    onNext = onNextMonth
                )
            }
        }

        // Budget Cards
        itemsIndexed(
            items = summary.groups,
            key = { _, group -> group.group.budget.id }
        ) { index, groupSpending ->
            val visible = remember { mutableStateOf(hasAnimated) }
            LaunchedEffect(Unit) {
                if (!hasAnimated) { delay((index + 1) * 50L); visible.value = true }
            }
            AnimatedVisibility(
                visible = visible.value,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + slideInVertically(
                    initialOffsetY = { slideOffsetPx },
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                )
            ) {
                BudgetOverviewCard(
                    groupSpending = groupSpending,
                    currency = uiState.currency,
                    isFirst = index == 0,
                    isLast = index == groupCount - 1,
                    onEdit = { onGroupClick(groupSpending.group.budget.id) },
                    onDelete = {
                        deleteGroupId = groupSpending.group.budget.id
                        deleteGroupName = groupSpending.group.budget.name
                    },
                    onMoveUp = { onMoveGroupUp(groupSpending.group.budget.id) },
                    onMoveDown = { onMoveGroupDown(groupSpending.group.budget.id) },
                    onViewHistory = { onNavigateToHistory(groupSpending.group.budget.id) },
                    onViewDetails = { onNavigateToDetail(groupSpending.group.budget.id) },
                    onCategoryClick = { onCategoryClick(groupSpending, it) },
                    onAddRate = onAddRate,
                    focused = groupSpending.group.budget.id == expandBudgetId,
                    onFocusShown = { expandBudgetId = null },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }

    // Delete confirmation dialog
    if (deleteGroupId != null) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.budgets_delete_title),
            message = stringResource(R.string.budgets_delete_message, deleteGroupName),
            confirmLabel = stringResource(R.string.budgets_action_delete),
            onConfirm = {
                deleteGroupId?.let { onDeleteGroup(it) }
                deleteGroupId = null
            },
            dismissLabel = stringResource(R.string.budgets_action_cancel),
            onDismiss = { deleteGroupId = null },
            icon = Iconax.Trash,
            destructive = true,
        )
    }
}

@Composable
private fun BudgetsHeader(modifier: Modifier = Modifier) {
    SectionHeaderV2(title = stringResource(R.string.budgets_title), modifier = modifier)
}

@Composable
private fun MonthSelector(
    year: Int,
    month: Int,
    isCurrentMonth: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val yearMonth = YearMonth.of(year, month)
    val formatter = AppDates.pattern("MMMM yyyy")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Plain arrows: a filled one beside a disabled one looked mismatched.
        IconButton(
            onClick = onPrevious,
            modifier = Modifier.size(Dimensions.Component.minTouchTarget)
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.budgets_previous_month),
                modifier = Modifier.size(Dimensions.Icon.medium)
            )
        }

        Spacer(modifier = Modifier.width(Spacing.md))

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = yearMonth.format(formatter),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
            )
        }

        Spacer(modifier = Modifier.width(Spacing.md))

        IconButton(
            onClick = onNext,
            enabled = !isCurrentMonth,
            modifier = Modifier.size(Dimensions.Component.minTouchTarget)
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(R.string.budgets_next_month),
                modifier = Modifier.size(Dimensions.Icon.medium)
            )
        }
    }
}

@Composable
internal fun BudgetOverviewCard(
    groupSpending: BudgetGroupSpending,
    currency: String,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onViewHistory: () -> Unit,
    onViewDetails: () -> Unit,
    onCategoryClick: (String) -> Unit,
    onAddRate: () -> Unit = {},
    focused: Boolean = false,
    onFocusShown: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val budget = groupSpending.group.budget
    var expanded by remember { mutableStateOf(false) }
    // The budget Budgets was opened on: its breakdown opens as it comes into view, once.
    LaunchedEffect(focused) {
        if (focused) {
            expanded = true
            onFocusShown()
        }
    }
    val hasBreakdown = groupSpending.categorySpending.isNotEmpty() ||
        (groupSpending.dailyCumulativeSpending.size >= 2 && groupSpending.dailyBudgetPace.isNotEmpty())
    val expansionState = stringResource(
        if (expanded) R.string.budget_hide_breakdown else R.string.budget_show_breakdown
    )

    val pctUsed = groupSpending.percentageUsed

    var animatedProgress by remember { mutableFloatStateOf(0f) }
    val animatedProgressState by animateFloatAsState(
        targetValue = animatedProgress,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "progressAnimation"
    )

    LaunchedEffect(pctUsed) {
        animatedProgress = (pctUsed / 100f).coerceIn(0f, 1f)
    }

    val budgetColor = budget.color.toColorOr(MaterialTheme.colorScheme.primary)
    val statusColor = budgetStatusColor(pctUsed)
    val barColor = budgetBarColor(pctUsed, budgetColor)

    // Cashiro's frosted glass, faint budget-colour border.
    GlassCard(
        onClick = if (hasBreakdown) ({ expanded = !expanded }) else null,
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                if (hasBreakdown) stateDescription = expansionState
            },
        // Cashiro BudgetCard: 1dp border at 10% of the budget colour.
        rimColor = budgetColor.copy(alpha = Dimensions.Alpha.divider),
        // The wash is painted by the column below so it covers the whole card.
        contentPadding = Dimensions.Padding.none
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .budgetColorWash(budgetColor)
                .animateContentSize(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                )
                .padding(horizontal = Spacing.md + Spacing.xs, vertical = Spacing.smd)
        ) {
            // Header: marker + UPPERCASE name, then history and the overflow menu.
            BudgetCardTitle(name = budget.name, markerColor = barColor) {
                BudgetHeroIconButton(
                    onClick = onViewHistory,
                    icon = Iconax.IconaxHistory,
                    contentDescription = stringResource(R.string.budgets_view_history)
                )
                Box {
                    var showMenu by remember { mutableStateOf(false) }
                    BudgetHeroIconButton(
                        onClick = { showMenu = true },
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(
                            R.string.budget_more_actions,
                            budget.name
                        )
                    )
                    BudgetOverflowMenu(
                        expanded = showMenu,
                        onDismiss = { showMenu = false },
                        isFirst = isFirst,
                        isLast = isLast,
                        onEdit = onEdit,
                        onViewHistory = onViewHistory,
                        onMoveUp = onMoveUp,
                        onMoveDown = onMoveDown,
                        onDelete = onDelete
                    )
                }
            }

            if (groupSpending.hasLimit) {
                Spacer(modifier = Modifier.height(Spacing.xs))
                BudgetHeroFigures(groupSpending = groupSpending, currency = currency)
                Spacer(modifier = Modifier.height(Spacing.md))
                BudgetProgressTrack(progress = animatedProgressState, color = barColor)
                Spacer(modifier = Modifier.height(Spacing.sm))

                // Footer: how much of the budget is used, then when the
                // budget's window renews (the overage is in the hero already).
                val percentText = stringResource(R.string.budgets_percent, pctUsed.toInt())
                val renewalText = budgetRenewalText(groupSpending)
                val footerText = buildAnnotatedString {
                    withStyle(SpanStyle(color = statusColor, fontWeight = FontWeight.SemiBold)) {
                        append(percentText)
                    }
                    append(" · ")
                    append(renewalText)
                }
                Text(
                    text = footerText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                RolloverLine(groupSpending, currency, onAddRate = onAddRate)
            } else if (groupSpending.isTrackingAllExpenses || groupSpending.limitNeedsRate(currency)) {
                Spacer(modifier = Modifier.height(Spacing.xs))
                BudgetCardCaption(text = stringResource(R.string.budgets_card_spent_label))
                Text(
                    text = CurrencyFormatter.formatCurrency(groupSpending.totalActual, currency),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Spacing.xs))
                if (groupSpending.limitNeedsRate(currency)) {
                    MissingRateLine(onAddRate = onAddRate)
                } else {
                    Text(
                        text = stringResource(R.string.budgets_tracking_all),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Actions: the breakdown affordance (the whole card toggles it) on
            // the left, "View details" on the right.
            Spacer(modifier = Modifier.height(Spacing.xs))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (hasBreakdown) Arrangement.SpaceBetween else Arrangement.End,
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                if (hasBreakdown) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = expansionState,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(Dimensions.Icon.inline),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = onViewDetails,
                    modifier = Modifier.defaultMinSize(minHeight = Dimensions.Component.minTouchTarget),
                ) {
                    Text(stringResource(R.string.budget_view_details))
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.inline),
                    )
                }
            }

            // Expandable category list + pace chart
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                ),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    // Per-budget spending pace chart
                    if (groupSpending.dailyCumulativeSpending.size >= 2 && groupSpending.dailyBudgetPace.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        // One chart per window and currency, so a picked day never carries over.
                        key(currency, groupSpending.windowStart) {
                            SpendingPaceChart(
                                cumulativeSpending = groupSpending.dailyCumulativeSpending,
                                budgetPace = groupSpending.dailyBudgetPace,
                                windowStart = groupSpending.windowStart,
                                currency = currency
                            )
                        }
                    }

                    if (groupSpending.categorySpending.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Spacer(modifier = Modifier.height(Spacing.xs))

                        groupSpending.categorySpending.forEach { catSpending ->
                            val catPctUsed = catSpending.percentageUsed
                            val catStatusColor: Color = when {
                                catPctUsed >= 90f -> MaterialTheme.colorScheme.error
                                catPctUsed >= 70f -> MaterialTheme.colorScheme.warning
                                else -> MaterialTheme.colorScheme.primary
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Spacing.sm))
                                    .clickable { onCategoryClick(catSpending.categoryName) }
                                    .padding(vertical = Spacing.sm, horizontal = Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                // Category icon in colored circle
                                Box(
                                    modifier = Modifier
                                        .size(Dimensions.Icon.list)
                                        .clip(CircleShape)
                                        .background(CategoryMapping.colorFor(catSpending.categoryName).copy(alpha = Dimensions.Alpha.tonalIconContainer)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CategoryIcon(
                                        category = catSpending.categoryName,
                                        size = Dimensions.Icon.inline,
                                        tint = CategoryMapping.colorFor(catSpending.categoryName)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = categoryLabel(catSpending.categoryName),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            // Explicit: the card's tinted container doesn't supply a
                                            // content colour, so this inherited black in dark mode.
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (catSpending.budgetAmount > BigDecimal.ZERO) {
                                            Text(
                                                text = stringResource(R.string.budgets_percent, catPctUsed.toInt()),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = catStatusColor
                                            )
                                        }
                                    }

                                    if (catSpending.budgetAmount > BigDecimal.ZERO) {
                                        Spacer(modifier = Modifier.height(Spacing.xs))
                                        val catBarShape = RoundedCornerShape(50)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(Dimensions.Component.progressBarHeight)
                                                .clip(catBarShape)
                                                .background(catStatusColor.copy(alpha = Dimensions.Alpha.tonalIconContainer))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(fraction = (catPctUsed / 100f).coerceIn(0f, 1f))
                                                    .fillMaxHeight()
                                                    .clip(catBarShape)
                                                    .background(catStatusColor)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(Spacing.xs))
                                        Text(
                                            text = stringResource(
                                                R.string.budgets_amount_of,
                                                CurrencyFormatter.formatCurrency(catSpending.actualAmount, currency),
                                                CurrencyFormatter.formatCurrency(catSpending.budgetAmount, currency)
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Text(
                                            text = CurrencyFormatter.formatCurrency(catSpending.actualAmount, currency),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpendingPaceChart(
    cumulativeSpending: List<BigDecimal>,
    budgetPace: List<BigDecimal>,
    windowStart: LocalDate,
    currency: String,
    modifier: Modifier = Modifier
) {
    val themeColors = MaterialTheme.colorScheme
    val isOverPace = cumulativeSpending.lastOrNull()?.let { actual ->
        budgetPace.getOrNull(cumulativeSpending.lastIndex.coerceAtMost(budgetPace.lastIndex))?.let { pace -> actual > pace }
    } ?: false
    val spendingColor = if (isOverPace) themeColors.error else themeColors.primary
    val actualLabel = stringResource(R.string.budgets_chart_actual)
    val budgetPaceLabel = stringResource(R.string.budgets_chart_pace)
    var showPaceInfo by rememberSaveable { mutableStateOf(false) }
    // A day read off the chart (upstream #1617): what was spent by then against the plan.
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    val selected = picked?.takeIf { !AmountPrivacy.hidden && it in cumulativeSpending.indices && it in budgetPace.indices }
    ClearSelectionOnBack(selected = selected != null) { picked = null }
    val actualPlot = remember(cumulativeSpending) { cumulativeSpending.map(BigDecimal::toDouble) }
    val planPlot = remember(budgetPace) { budgetPace.map(BigDecimal::toDouble) }
    // Our one compact unit for the whole axis.
    val yLabel = remember(actualPlot, planPlot, currency) { CurrencyFormatter.chartFormatter(currency, actualPlot + planPlot) }
    val dateFormat = AppDates.dateFormatter()
    val dayMonth = AppDates.dayMonthFormatter()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        ScrubLineChart(
            values = actualPlot,
            comparison = planPlot,
            selectedIndex = selected,
            onSelect = { index: Int? -> picked = index }.takeUnless { AmountPrivacy.hidden },
            yLabel = yLabel,
            xLabel = { index -> windowStart.plusDays(index.toLong()).format(dayMonth) },
            contentDescription = stringResource(
                R.string.line_chart_summary,
                actualLabel,
                windowStart.format(dateFormat),
                windowStart.plusDays(cumulativeSpending.lastIndex.toLong()).format(dateFormat),
                CurrencyFormatter.formatCurrency(cumulativeSpending.max(), currency),
                CurrencyFormatter.formatCurrency(cumulativeSpending.min(), currency)
            ),
            lineColor = spendingColor,
            height = Dimensions.Component.chartCompactHeight
        )
        if (selected != null) {
            val day = paceDay(windowStart, selected, cumulativeSpending[selected], budgetPace[selected], currency)
            val date = day.date.format(dayMonth)
            val spent = CurrencyFormatter.formatCurrency(day.spent, currency)
            val plan = CurrencyFormatter.formatCurrency(day.plan, currency)
            val gap = CurrencyFormatter.formatCurrency(day.gap.abs(), currency)
            Text(
                text = when (day.gap.signum()) {
                    1 -> stringResource(R.string.plan_budget_pace_day_over, date, spent, plan, gap)
                    -1 -> stringResource(R.string.plan_budget_pace_day_under, date, spent, plan, gap)
                    else -> stringResource(R.string.plan_budget_pace_day_on, date, spent, plan)
                },
                style = MaterialTheme.typography.bodySmall,
                color = themeColors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        Spacer(modifier = Modifier.height(Spacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Tapping the legend explains what "pace" means.
            Row(
                modifier = Modifier.paceInfoToggle { showPaceInfo = !showPaceInfo },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimensions.Component.legendDot)
                        .clip(CircleShape)
                        .background(spendingColor)
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Text(
                    text = actualLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = themeColors.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(Spacing.md))
                Box(
                    modifier = Modifier
                        .size(Dimensions.Component.legendDot)
                        .clip(CircleShape)
                        .background(themeColors.onSurfaceVariant.copy(alpha = 0.4f))
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Text(
                    text = budgetPaceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = themeColors.onSurfaceVariant
                )
            }
        }
        PaceInfo(visible = showPaceInfo, text = stringResource(R.string.budget_pace_explainer))
    }
}

/** The overview card's overflow actions; Delete still goes through the confirmation dialog. */
@Composable
private fun BudgetOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isFirst: Boolean,
    isLast: Boolean,
    onEdit: () -> Unit,
    onViewHistory: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    PennyWiseDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        AccountMenuItem(
            text = stringResource(R.string.budget_edit),
            icon = Iconax.Edit2,
            onClick = {
                onDismiss()
                onEdit()
            },
        )
        AccountMenuItem(
            text = stringResource(R.string.budgets_view_history),
            icon = Iconax.History,
            onClick = {
                onDismiss()
                onViewHistory()
            },
        )
        AccountMenuItem(
            text = stringResource(R.string.budgets_move_up),
            icon = Icons.Rounded.KeyboardArrowUp,
            onClick = {
                onDismiss()
                onMoveUp()
            },
            enabled = !isFirst,
        )
        AccountMenuItem(
            text = stringResource(R.string.budgets_move_down),
            icon = Icons.Rounded.KeyboardArrowDown,
            onClick = {
                onDismiss()
                onMoveDown()
            },
            enabled = !isLast,
        )
        AccountMenuItem(
            text = stringResource(R.string.budget_delete),
            icon = Iconax.Trash,
            onClick = {
                onDismiss()
                onDelete()
            },
            destructive = true,
        )
    }
}

/**
 * The rows behind a budget's category line: [category] over the days its spend was counted, in
 * every profile, as a budget isn't kept per profile. With [currencyOnly] only rows written in
 * [currency], as a budget counts outside unified mode; without it every currency, converted.
 */
data class BudgetCategoryRows(
    val category: String,
    val start: LocalDate,
    val end: LocalDate,
    val currency: String,
    val currencyOnly: Boolean,
    /** The budget's other lines, left out of [category]'s sub-categories (#1425). */
    val without: List<String> = emptyList(),
)

/**
 * [category]'s line on this card as [BudgetCategoryRows]: the budget's own window, not the list's
 * This Month, up to the day its spend runs to.
 */
internal fun BudgetGroupSpending.categoryRows(category: String, currency: String, unified: Boolean) = BudgetCategoryRows(
    category = category,
    start = windowStart,
    end = minOf(windowEnd, displayedCapDate).coerceAtLeast(windowStart),
    currency = currency,
    currencyOnly = !unified,
    without = group.categories.filter { it.matchType == null && it.categoryName != category }.map { it.categoryName },
)

/** A day on a budget's pace chart: [spent] by then against the even-pace [plan], [gap] over it (negative: under). */
internal data class PaceDay(val date: LocalDate, val spent: BigDecimal, val plan: BigDecimal) {
    val gap: BigDecimal get() = spent - plan
}

/** Rounded to the precision the amounts are shown in, before the gap is measured (upstream #1617). */
internal fun paceDay(windowStart: LocalDate, index: Int, spent: BigDecimal, plan: BigDecimal, currency: String): PaceDay {
    val digits = MinorUnits.digits(currency)
    return PaceDay(
        date = windowStart.plusDays(index.toLong()),
        spent = spent.setScale(digits, java.math.RoundingMode.HALF_EVEN),
        plan = plan.setScale(digits, java.math.RoundingMode.HALF_EVEN)
    )
}
