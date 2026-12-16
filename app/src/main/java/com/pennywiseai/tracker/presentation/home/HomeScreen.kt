package com.pennywiseai.tracker.presentation.home

import com.pennywiseai.tracker.ui.components.PennyWiseFormSheet
import com.pennywiseai.tracker.domain.spending.defaultTypeFilter
import androidx.compose.runtime.DisposableEffect
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.utils.AmountPrivacy
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.preferences.CoverStyle
import com.pennywiseai.tracker.data.preferences.HomeSection
import com.pennywiseai.tracker.data.preferences.HomeShortcut
import com.pennywiseai.tracker.domain.model.buildProfileAccountKeys
import com.pennywiseai.tracker.data.trip.runningTripOf
import com.pennywiseai.tracker.domain.model.TransactionTypeFilter
import com.pennywiseai.tracker.domain.review.ReviewKind
import com.pennywiseai.tracker.domain.spending.CardTotals
import com.pennywiseai.tracker.presentation.people.initialsOf
import com.pennywiseai.tracker.presentation.review.ReviewPromptBanner
import com.pennywiseai.tracker.presentation.settings.BackgroundAccessViewModel
import com.pennywiseai.tracker.presentation.subscriptions.withoutLeadingSymbols
import com.pennywiseai.tracker.receiver.QuickCategoryPickerActivity
import com.pennywiseai.tracker.ui.animations.StaggeredEntrance
import com.pennywiseai.tracker.ui.components.AVATAR_STACK_STEP
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.CoverGradientBanner
import com.pennywiseai.tracker.ui.components.HomeBannerImage
import com.pennywiseai.tracker.ui.components.HomeTopBar
import com.pennywiseai.tracker.ui.components.IdentityAvatar
import com.pennywiseai.tracker.ui.components.LocalNavDock
import com.pennywiseai.tracker.ui.components.PaydaySuggestionCard
import com.pennywiseai.tracker.ui.components.PennyWiseAlertDialog
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.RecurringSuggestionsCard
import com.pennywiseai.tracker.ui.components.SmsAccessCard
import com.pennywiseai.tracker.ui.components.SubscriptionIconsStack
import com.pennywiseai.tracker.ui.components.TrackingProblemCard
import com.pennywiseai.tracker.ui.components.aliasesByKey
import com.pennywiseai.tracker.ui.components.cards.AccountCarousel
import com.pennywiseai.tracker.ui.components.cards.BudgetCarousel
import com.pennywiseai.tracker.ui.components.cards.CashFlowCard
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.GroupCard
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.HomeGroupCard
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.cards.TransactionItem
import com.pennywiseai.tracker.ui.components.cards.cashFlowHasChannels
import com.pennywiseai.tracker.ui.components.cards.homeGroupAmountLines
import com.pennywiseai.tracker.ui.components.legibleOn
import com.pennywiseai.tracker.ui.components.pennyWiseFabContainerColor
import com.pennywiseai.tracker.ui.components.pennyWiseFabContentColor
import com.pennywiseai.tracker.ui.components.pennyWiseSwitchColors
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.components.rememberSmsAccess
import com.pennywiseai.tracker.ui.components.rememberTripNow
import com.pennywiseai.tracker.ui.components.skeleton.BalanceCardSkeleton
import com.pennywiseai.tracker.ui.components.skeleton.TransactionItemSkeleton
import com.pennywiseai.tracker.ui.components.spotlightTarget
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.ExportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Gallery
import com.pennywiseai.tracker.ui.icons.iconax.Grid2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.MedalStar
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.icons.iconax.RefreshCircle
import com.pennywiseai.tracker.ui.icons.iconax.Search
import com.pennywiseai.tracker.ui.icons.iconax.Setting2
import com.pennywiseai.tracker.ui.icons.iconax.StatusUp
import com.pennywiseai.tracker.ui.icons.iconax.Sync
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.theme.*
import com.pennywiseai.tracker.ui.theme.debt
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.Money
import com.pennywiseai.tracker.utils.TrackingProblem
import com.pennywiseai.tracker.utils.canReceiveSms
import com.pennywiseai.tracker.utils.trackingProblem
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Distance each card travels on the first-composition entrance animation. */
private val ENTRANCE_SLIDE_DISTANCE = Spacing.lg

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    splitGroupsViewModel: com.pennywiseai.tracker.presentation.split.HomeSplitGroupsViewModel = hiltViewModel(),
    backgroundAccess: BackgroundAccessViewModel = hiltViewModel(),
    insightsViewModel: com.pennywiseai.tracker.presentation.insights.InsightsViewModel = hiltViewModel(),
    onAccountClick: (bankName: String, accountLast4: String) -> Unit,
    coverStyle: CoverStyle = CoverStyle.AURORA,
    blurEffects: Boolean = false,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToPersonalDashboard: () -> Unit = {},
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToTransactionsWithSearch: () -> Unit = {},
    onNavigateToSubscriptions: () -> Unit = {},
    onNavigateToReview: (ReviewKind) -> Unit = {},
    /** Opens the Week review on the week starting that day. */
    onNavigateToWeekReview: (java.time.LocalDate) -> Unit = {},
    onNavigateToInsights: () -> Unit = {},
    onNavigateToNetWorth: (currency: String) -> Unit = {},
    onNavigateToShareStudio: () -> Unit = {},
    onNavigateToAchievements: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToLoans: () -> Unit = {},
    onNavigateToReimbursements: () -> Unit = {},
    onNavigateToTransactionGroups: () -> Unit = {},
    /** Split groups (people groups): the list, and one group's page. */
    onNavigateToPeopleGroups: () -> Unit = {},
    onPeopleGroupClick: (Long) -> Unit = {},
    onLoanClick: (Long) -> Unit = {},
    onNavigateToAddScreen: () -> Unit = {},
    onNavigateToManageAccounts: () -> Unit = {},
    onNavigateToBackgroundAccess: () -> Unit = {},
    onNavigateToSmsCheckup: () -> Unit = {},
    onTransactionClick: (Long) -> Unit = {},
    onGroupClick: (Long) -> Unit = {},
    onGoalClick: (Long) -> Unit = {},
    /** A budget card opens that budget; a bill opens Bills on it; a figure opens its rows (upstream #1500). */
    onBudgetClick: (Long) -> Unit = {},
    onBillClick: (Long) -> Unit = {},
    onOpenFigureRows: (HomeFigureRows) -> Unit = {},
    onNavigateToCalendar: () -> Unit = {},
    onNavigateToRecurring: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onFabPositioned: (Rect) -> Unit = {},
    /** Whether a sheet or dialog is open over Home: an app update's sheet and restart wait for it. */
    onOverlayChange: (Boolean) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentCycleWindow by viewModel.currentCycleWindow.collectAsState()
    val deletedTransaction by viewModel.deletedTransaction.collectAsState()
    val smsScanWorkInfo by viewModel.smsScanWorkInfo.collectAsState()
    val groupSummaries by viewModel.groupSummaries.collectAsState()
    // Split groups (people groups) card: its own small ViewModel, so Home's stays as it is.
    val splitGroups by splitGroupsViewModel.summaries.collectAsStateWithLifecycle()
    // A split row's category is its parts: it doesn't need one of its own (#1544).
    val splitCounts by viewModel.splitCounts.collectAsStateWithLifecycle()
    // Moves on its own when a trip starts or ends by time, not only when the data changes.
    val tripNow = rememberTripNow(groupSummaries.map { it.group })
    val runningTrip = runningTripOf(groupSummaries, tripNow)
    var stopTripId by rememberSaveable { mutableStateOf<Long?>(null) }
    val goals by viewModel.goals.collectAsStateWithLifecycle()
    val pendingReimbursements by viewModel.pendingReimbursements.collectAsStateWithLifecycle()
    val homeSectionLayout by viewModel.homeSectionLayout.collectAsStateWithLifecycle()
    val reviewPrompt by viewModel.reviewPrompt.collectAsStateWithLifecycle()
    val unsorted by viewModel.unsorted.collectAsStateWithLifecycle()
    val homeShortcuts by viewModel.homeShortcuts.collectAsStateWithLifecycle()
    val paydaySuggestion by viewModel.paydaySuggestion.collectAsStateWithLifecycle()
    val recurringSuggestions by viewModel.recurringSuggestions.collectAsStateWithLifecycle()
    val safeToSpend by viewModel.safeToSpend.collectAsStateWithLifecycle()
    val weeklyGuess by viewModel.weeklyGuess.collectAsStateWithLifecycle()
    val guessSheet by viewModel.guessSheet.collectAsStateWithLifecycle()
    var showSafeToSpendSheet by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // State for full resync confirmation dialog
    var showFullResyncDialog by remember { mutableStateOf(false) }
    // A rebuild from scratch asks a second time (#1555).
    var confirmRebuild by rememberSaveable { mutableStateOf(false) }

    // Bottom sheet menu state
    var showMenuSheet by remember { mutableStateOf(false) }
    // Cashiro's currency chip opens a picker listing the currencies the user holds.
    var showCurrencySheet by remember { mutableStateOf(false) }
    var showEditWidgetsSheet by remember { mutableStateOf(false) }
    val sheetState = rememberBottomSheetState(SheetValue.Hidden)

    val context = LocalContext.current
    val deletedMessage = stringResource(R.string.txn_moved_to_trash)
    val undoLabel = stringResource(R.string.home_undo)

    // Haptic feedback
    val view = LocalView.current

    // Home's shortcut row (upstream #1370). While Unsorted is in it, the "Needs a
    // category" card steps aside so the count isn't on Home twice.
    val nothingToSort = stringResource(R.string.home_shortcut_nothing_to_sort)
    val unsortedInShortcuts = HomeShortcut.UNSORTED in homeShortcuts &&
        homeSectionLayout.any { it.first == HomeSection.SHORTCUTS && it.second }
    val openShortcut: (HomeShortcut) -> Unit = { shortcut ->
        when (shortcut) {
            HomeShortcut.UNSORTED -> if (unsorted.isNotEmpty()) {
                context.startActivity(QuickCategoryPickerActivity.walk(context, unsorted, fromHome = true))
            } else {
                scope.launch { snackbarHostState.showSnackbar(nothingToSort, duration = SnackbarDuration.Short) }
            }
            HomeShortcut.SEARCH -> onNavigateToTransactionsWithSearch()
            HomeShortcut.BILLS -> onNavigateToSubscriptions()
            HomeShortcut.CALENDAR -> onNavigateToCalendar()
            HomeShortcut.ACCOUNTS -> onNavigateToManageAccounts()
            HomeShortcut.BUDGETS -> onNavigateToBudgets()
            HomeShortcut.GOALS -> onNavigateToGoals()
            HomeShortcut.REVIEW -> onNavigateToReview(ReviewKind.MONTH)
            HomeShortcut.RECURRING -> onNavigateToRecurring()
            HomeShortcut.CHECKUP -> onNavigateToSmsCheckup()
        }
    }

    // Set while the floating nav bar is up: Sync docks beside it, and Add
    // moves to the header so no FAB stack floats over the content.
    val navDock = LocalNavDock.current

    // A grant from the card, the sync button or app settings starts the first scan.
    val smsAccess = rememberSmsAccess(onGranted = viewModel::onSmsAccessGranted)
    // Recreated while App info was open: access starts granted, so onGranted never fires.
    LaunchedEffect(smsAccess.granted) {
        if (smsAccess.granted) viewModel.runPendingScan()
    }
    LaunchedEffect(uiState.smsAccessNeeded) {
        if (uiState.smsAccessNeeded) {
            viewModel.onSmsAccessPrompted()
            smsAccess.request()
        }
    }

    // Fixes happen in system Settings, so every check reruns on return.
    // Only loaded while the section is shown: hidden, it costs nothing.
    val topInsights = if (homeSectionLayout.contains(HomeSection.INSIGHTS to true)) {
        com.pennywiseai.tracker.presentation.insights.homeInsights(
            active = insightsViewModel.active.collectAsStateWithLifecycle().value,
            budgetsOnHome = homeSectionLayout.contains(HomeSection.BUDGETS to true) && uiState.budgetSummary != null,
        )
    } else {
        emptyList()
    }
    val backgroundState by backgroundAccess.state.collectAsStateWithLifecycle()
    var canReceiveSms by remember { mutableStateOf(context.canReceiveSms()) }
    // Read on resume too, so a snooze that ran out while Home sat in the background ends.
    var resumedAtMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        backgroundAccess.refresh()
        canReceiveSms = context.canReceiveSms()
        resumedAtMillis = System.currentTimeMillis()
        onPauseOrDispose { }
    }
    val trackingCardSnoozedUntil by viewModel.trackingCardSnoozedUntil.collectAsStateWithLifecycle()
    val trackingIssue = trackingProblem(smsAccess.granted && canReceiveSms, backgroundState)
        .takeIf { resumedAtMillis >= trackingCardSnoozedUntil }

    // Say a cash spend, or ask: the quick add sheet listens, on phones with a recognizer.
    val onVoiceClick = remember(context) {
        { context.startActivity(com.pennywiseai.tracker.core.QuickAddIntent.voice(context)) }
            .takeIf { com.pennywiseai.tracker.ui.voice.VoiceInput.isAvailable(context) }
    }

    // Haptic on successful SMS scan completion
    LaunchedEffect(smsScanWorkInfo?.state) {
        if (smsScanWorkInfo?.state == WorkInfo.State.SUCCEEDED) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        }
    }

    // Scroll behaviors for collapsible TopAppBar
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    // Haze state for TopAppBar blur
    val hazeState = remember { HazeState() }

    // Haze state for banner blur effect
    val hazeStateBanner = remember { HazeState() }

    // LazyColumn scroll state for overscroll physics
    val lazyListState = rememberLazyListState()

    // Staggered entrance animation state — only animates on first composition.
    // Each item's effect checks its own `visible`, not hasAnimated: an item composed
    // just before hasAnimated flips would otherwise skip its reveal and stay hidden.
    var hasAnimated by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { ENTRANCE_SLIDE_DISTANCE.roundToPx() }
    val motion = MaterialTheme.motionScheme

    // Mark entrance animation as complete after all stagger delays have fired
    LaunchedEffect(Unit) {
        if (!hasAnimated) {
            delay(350) // slightly after the last stagger (300ms)
            hasAnimated = true
        }
    }

    // Check for in-app reviews when the screen is first displayed (updates: MainActivity)
    LaunchedEffect(Unit) {
        // Refresh account balances to ensure proper currency conversion
        viewModel.refreshAccountBalances()

        (activity as? ComponentActivity)?.let { viewModel.checkForInAppReview(it) }
    }

    // A new day (on resume, or at midnight while Home stays open) moves the forecast and
    // Safe to spend on, even with no data change.
    val day = com.pennywiseai.tracker.presentation.common.rememberToday()
    LaunchedEffect(day) {
        viewModel.refreshDate()
        insightsViewModel.refreshDate()
    }

    // This cycle's rows of a type ([TransactionTypeFilter.ALL] for every type) up to today, as
    // Home counted them: its profile, and its one currency unless unified mode converts every
    // currency into it. A future-dated row counts on its own day, so the rows stop at today.
    val openFigureRows: (TransactionTypeFilter) -> Unit = { type ->
        onOpenFigureRows(
            HomeFigureRows(
                type = type,
                start = currentCycleWindow.first,
                end = maxOf(currentCycleWindow.first, day),
                currency = uiState.selectedCurrency,
                currencyOnly = !uiState.isUnifiedMode,
                profileId = uiState.selectedProfileId,
            )
        )
    }

    // Refresh hidden accounts whenever this screen becomes visible
    // This ensures changes from ManageAccountsScreen are reflected immediately
    DisposableEffect(Unit) {
        viewModel.refreshHiddenAccounts()
        onDispose { }
    }

    // Handle delete undo snackbar
    LaunchedEffect(deletedTransaction) {
        deletedTransaction?.let { transaction ->
            // Clear the state immediately to prevent re-triggering
            viewModel.clearDeletedTransaction()

            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = deletedMessage,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    // Pass the transaction directly since state is already cleared
                    viewModel.undoDeleteTransaction(transaction)
                }
            }
        }
    }

    // Clear snackbar when navigating away
    DisposableEffect(Unit) {
        onDispose {
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        // The bottom nav bar is overlaid on top of this Scaffold by MainScreen,
        // so pad the host clear of it — otherwise snackbars (notably the
        // "restart to apply update" prompt) render behind the nav bar.
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = Dimensions.Component.bottomBarHeight)
            )
        },
        topBar = {
            HomeTopBar(
                title = stringResource(R.string.home_top_bar_title),
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                hazeState = hazeState,
                blurEffects = blurEffects,
                // Compact bar, leading: the avatar. Same tap behaviour as the
                // expanded greeting row.
                navigationContent = {
                    ProfileAvatar(
                        userName = uiState.userName,
                        profileImageUri = uiState.profileImageUri,
                        profileBackgroundColor = uiState.profileBackgroundColor,
                        onClick = onNavigateToPersonalDashboard,
                        // The bar already insets its icons by 4dp; this brings the
                        // avatar to the 16dp screen gutter the cards below use.
                        modifier = Modifier.padding(start = Spacing.smd),
                        size = Dimensions.Component.iconButton
                    )
                },
                // Compact bar, trailing: just Cashiro's "…" menu. The profile
                // switcher lives in the expanded greeting row, so the
                // centred title never has to share the bar with them.
                actionContent = {
                    val containerColor = MaterialTheme.colorScheme.surfaceContainer
                    val buttonColor = if (blurEffects) containerColor.copy(alpha = 0.5f) else containerColor
                    HomeBarCircleButton(
                        onClick = { showMenuSheet = true },
                        containerColor = buttonColor,
                        modifier = Modifier.padding(end = Spacing.smd)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = stringResource(R.string.home_more_options),
                            tint = MaterialTheme.colorScheme.inverseSurface,
                            modifier = Modifier.size(Dimensions.Icon.medium)
                        )
                    }
                },
                expandedContent = {
                    GreetingCard(
                        userName = uiState.userName,
                        profileImageUri = uiState.profileImageUri,
                        profileBackgroundColor = uiState.profileBackgroundColor,
                        onAvatarClick = onNavigateToPersonalDashboard,
                        onMenuClick = { showMenuSheet = true },
                        onAddClick = onNavigateToAddScreen.takeIf { navDock != null },
                        onVoiceClick = onVoiceClick,
                        profiles = uiState.profiles,
                        selectedProfileId = uiState.selectedProfileId,
                        onProfileSelected = { viewModel.updateSelectedProfile(it) },
                        cycleEnd = currentCycleWindow.second
                    )
                }
            )
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            // Banner at y=0 — paints behind the transparent TopAppBar.
            // Toggle on: the user's photo, else the bundled default banner (as in
            // Cashiro). Toggle off: the chosen cover style.
            // It scrolls away with the first card instead of staying pinned, so the
            // scenery never shows through the cards further down the page.
            val bannerScroll = Modifier.graphicsLayer {
                if (lazyListState.firstVisibleItemIndex > 0) {
                    alpha = 0f
                } else {
                    val scrolled = lazyListState.firstVisibleItemScrollOffset.toFloat()
                    translationY = -scrolled
                    // Gone before the first card has fully left, so it never pops out.
                    alpha = (1f - scrolled / (size.height * BANNER_FADE_FRACTION)).coerceIn(0f, 1f)
                }
            }
            if (uiState.showHomeBanner) {
                HomeBannerImage(
                    imageUri = uiState.homeBannerUri,
                    hazeStateBanner = hazeStateBanner,
                    modifier = Modifier.align(Alignment.TopCenter).then(bannerScroll)
                )
            } else if (coverStyle != CoverStyle.NONE) {
                CoverGradientBanner(
                    coverStyle = coverStyle,
                    hazeStateBanner = hazeStateBanner,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .then(bannerScroll)
                )
            }

            // LazyColumn scrolls over the banner
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState)
                    .overScrollVertical(),
                flingBehavior = rememberOverscrollFlingBehavior { lazyListState },
                contentPadding = PaddingValues(
                    top = Dimensions.Padding.content + paddingValues.calculateTopPadding(),
                    // Lets the last card scroll fully clear of the floating Add + Sync
                    // stack (which sits above the nav bar), so nothing has to rest
                    // underneath the FABs.
                    bottom = homeListBottomPadding(paddingValues.calculateBottomPadding())
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                // 1. Balance Card (0ms delay)
                item {
                    val visible = remember { mutableStateOf(hasAnimated) }
                    LaunchedEffect(Unit) {
                        if (!visible.value) { delay(0); visible.value = true }
                    }
                    AnimatedVisibility(
                        visible = visible.value,
                        enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                            initialOffsetY = { slideOffsetPx },
                            animationSpec = motion.defaultSpatialSpec()
                        )
                    ) {
                        // The month's totals too: until they load, their zeros aren't real (upstream #1448).
                        if (!uiState.isBalanceReady || !uiState.isMonthReady) {
                            BalanceCardSkeleton(
                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                            )
                        } else {
                            com.pennywiseai.tracker.ui.components.cards.BalanceCard(
                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                                blurEffects = blurEffects,
                                hazeState = hazeStateBanner,
                                userName = uiState.userName,
                                netWorth = uiState.netWorth,
                                netWorthAssets = uiState.netWorthAssets,
                                hasNetWorth = uiState.hasNetWorth,
                                isNetWorthApproximate = uiState.isNetWorthApproximate,
                                netWorthChangePercent = uiState.netWorthChangePercent,
                                currentYearTotal = uiState.currentYearTotal,
                                monthlyChange = uiState.monthlyChange,
                                monthlyChangePercent = uiState.monthlyChangePercent,
                                currency = uiState.selectedCurrency,
                                currentMonthIncome = uiState.currentMonthIncome,
                                currentMonthExpenses = uiState.currentMonthExpenses,
                                currentMonthLent = uiState.currentMonthLent,
                                currentMonthTotal = uiState.currentMonthTotal,
                                balanceHistory = uiState.balanceHistory,
                                balanceHistoryEndDate = uiState.balanceHistoryEndDate,
                                isBalanceHistoryApproximate = uiState.isBalanceHistoryApproximate,
                                spendingHistory = uiState.spendingHistory,
                                lastMonthSpendingHistory = uiState.lastMonthSpendingHistory,
                                lastMonthSpending = uiState.lastMonthExpenses,
                                availableCurrencies = uiState.availableCurrencies,
                                isUnifiedMode = uiState.isUnifiedMode,
                                isBalanceHidden = uiState.isBalanceHidden,
                                onToggleBalanceVisibility = { viewModel.toggleBalanceVisibility() },
                                onCurrencyClick = { showCurrencySheet = true },
                                onShowBreakdown = { viewModel.showBreakdownDialog() },
                                accountBalances = uiState.accountBalances,
                                creditCards = uiState.creditCards,
                                loanAccounts = uiState.loanAccounts,
                                totalAvailableCredit = uiState.totalAvailableCredit,
                                forecast = uiState.spendForecast,
                                onAccountClick = onAccountClick,
                                onOpenNetWorth = { onNavigateToNetWorth(uiState.selectedCurrency) },
                                onOpenIncome = { openFigureRows(TransactionTypeFilter.INCOME) },
                                // Spending (card spend too) when that's how Home counts this figure.
                                onOpenExpenses = {
                                    openFigureRows(defaultTypeFilter(uiState.countCreditCardAsExpense))
                                }
                            )
                        }
                    }
                }

                // Without SMS access nothing gets tracked: ask right under the balance card,
                // above the fold, not at the bottom of the list behind the nav bar.
                if (!smsAccess.granted && !uiState.isLoading && uiState.recentItems.isEmpty()) {
                    item(key = "sms_access") {
                        SmsAccessCard(
                            access = smsAccess,
                            onRequest = { viewModel.scanSmsMessages() },
                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                        )
                    }
                } else if (trackingIssue != null && !uiState.isLoading) {
                    // Tracking was set up but something now blocks it (#1052).
                    item(key = "tracking_problem") {
                        TrackingProblemCard(
                            problem = trackingIssue,
                            onFix = {
                                if (trackingIssue == TrackingProblem.SMS_ACCESS) {
                                    smsAccess.request()
                                } else {
                                    onNavigateToBackgroundAccess()
                                }
                            },
                            onCheckup = onNavigateToSmsCheckup,
                            onDismiss = { viewModel.snoozeTrackingCard() },
                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                        )
                    }
                }

                // A running trip (#1520): one compact row under the balance card. Not a hideable
                // section: it only exists while a trip runs and ends with it.
                runningTrip?.let { trip ->
                    item(key = "running_trip") {
                        HomeTripChip(
                            summary = trip,
                            onOpen = { onGroupClick(trip.group.id) },
                            onStop = { stopTripId = trip.group.id },
                            blurEffects = blurEffects,
                            hazeState = hazeStateBanner,
                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                        )
                    }
                }

                // 1.2. One prompt at a time: the finished period's review, else the one-time
                // payday suggestion, else untracked recurring bills.
                val payday = paydaySuggestion
                val recurring = recurringSuggestions
                val prompt = reviewPrompt
                val guess = weeklyGuess
                if (prompt != null) {
                    item {
                        ReviewPromptBanner(
                            prompt = prompt,
                            onOpen = {
                                viewModel.markReviewPromptHandled()
                                onNavigateToReview(prompt.kind)
                            },
                            onDismiss = { viewModel.markReviewPromptHandled() },
                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                        )
                    }
                } else if (payday != null) {
                    item {
                        PaydaySuggestionCard(
                            day = payday,
                            onAccept = { viewModel.acceptPaydaySuggestion(payday) },
                            onDismiss = { viewModel.dismissPaydaySuggestion() },
                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                            blurEffects = blurEffects,
                            hazeState = hazeStateBanner,
                        )
                    }
                } else if (recurring != null) {
                    item {
                        RecurringSuggestionsCard(
                            merchantNames = recurring.map { it.merchantName },
                            onReview = onNavigateToSubscriptions,
                            onDismiss = { viewModel.dismissRecurringSuggestions(recurring) },
                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                            blurEffects = blurEffects,
                            hazeState = hazeStateBanner,
                        )
                    }
                } else if (guess != null && !uiState.isScanning && !AmountPrivacy.hidden) {
                    // Last week's guess comes back every week, so it waits behind the
                    // one-time cards above, and for a running import (the figure would
                    // move under it). Hidden amounts hide it.
                    item {
                        WeeklyGuessCard(
                            question = guess,
                            onOpen = viewModel::openWeeklyGuess,
                            onDismiss = viewModel::dismissWeeklyGuess,
                            onStop = viewModel::stopWeeklyGuess,
                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                        )
                    }
                }

                // 2–6. User-orderable sections (#770). Hidden ones are absent from the
                // list entirely; the entrance stagger follows the *displayed* position so
                // it survives reordering. Each branch keeps its own data guard.
                val visibleSections = homeSectionLayout.filter { it.second }.map { it.first }
                for ((index, section) in visibleSections.withIndex()) {
                    val delayMs = 50L * (index + 1)
                    when (section) {
                        HomeSection.SHORTCUTS -> {
                            item(key = section.name) {
                                StaggeredEntrance(delayMs = delayMs, skip = hasAnimated) {
                                    HomeShortcuts(
                                        shortcuts = homeShortcuts,
                                        unsortedCount = unsorted.size,
                                        onOpen = openShortcut,
                                        onEdit = viewModel::editHomeShortcuts,
                                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                                    )
                                }
                            }
                        }
                        HomeSection.SAFE_TO_SPEND -> {
                            // Only once there's a spendable account with a balance.
                            safeToSpend?.let { state ->
                                item(key = section.name) {
                                    val visible = remember { mutableStateOf(hasAnimated) }
                                    LaunchedEffect(Unit) {
                                        if (!visible.value) { delay(delayMs); visible.value = true }
                                    }
                                    AnimatedVisibility(
                                        visible = visible.value,
                                        enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                            initialOffsetY = { slideOffsetPx },
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                    ) {
                                        SafeToSpendCard(
                                            state = state,
                                            isBalanceHidden = uiState.isBalanceHidden,
                                            onReveal = { viewModel.toggleBalanceVisibility() },
                                            onOpenBreakdown = { showSafeToSpendSheet = true },
                                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                                            blurEffects = blurEffects,
                                            hazeState = hazeStateBanner
                                        )
                                    }
                                }
                            }
                        }
                        HomeSection.BUDGETS -> {
                            // 2. Budget Carousel
                            uiState.budgetSummary?.let { summary ->
                                item(key = section.name) {
                                    val visible = remember { mutableStateOf(hasAnimated) }
                                    LaunchedEffect(Unit) {
                                        if (!visible.value) { delay(delayMs); visible.value = true }
                                    }
                                    AnimatedVisibility(
                                        visible = visible.value,
                                        enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                            initialOffsetY = { slideOffsetPx },
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                    ) {
                                        // Header-less, as in Cashiro: the carousel's cards name
                                        // their budgets and open the Budgets screen on tap.
                                        BudgetCarousel(
                                            summary = summary,
                                            onClick = onBudgetClick,
                                            onCreateBudget = onNavigateToBudgets,
                                            blurEffects = blurEffects,
                                            hazeState = hazeStateBanner
                                        )
                                    }
                                }
                            }
                        }
                        HomeSection.UNSORTED -> {
                            // This cycle's rows still in Others (#1049), walked in the recap's picker.
                            // Steps aside while the Unsorted shortcut carries the same count.
                            if (unsorted.isNotEmpty() && !unsortedInShortcuts) {
                                item(key = section.name) {
                                    StaggeredEntrance(delayMs = delayMs, skip = hasAnimated) {
                                        HomeUnsortedCard(
                                            count = unsorted.size,
                                            onSort = {
                                                context.startActivity(
                                                    QuickCategoryPickerActivity.walk(context, unsorted, fromHome = true)
                                                )
                                            },
                                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                                        )
                                    }
                                }
                            }
                        }
                        HomeSection.INSIGHTS -> {
                            // What needs attention this cycle; absent until there's something to say.
                            if (topInsights.isNotEmpty()) {
                                item(key = section.name) {
                                    StaggeredEntrance(delayMs = delayMs, skip = hasAnimated) {
                                        HomeInsightsSection(
                                            insights = topInsights,
                                            homeCurrency = uiState.selectedCurrency,
                                            onNavigateToInsights = onNavigateToInsights
                                        )
                                    }
                                }
                            }
                        }
                        HomeSection.GOALS -> {
                            // 2.25. Goals (#914) — only when there's a non-archived goal.
                            if (goals.isNotEmpty()) {
                                item(key = section.name) {
                                    val visible = remember { mutableStateOf(hasAnimated) }
                                    LaunchedEffect(Unit) {
                                        if (!visible.value) { delay(delayMs); visible.value = true }
                                    }
                                    AnimatedVisibility(
                                        visible = visible.value,
                                        enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                            initialOffsetY = { slideOffsetPx },
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                    ) {
                                        // The header sits on the page above the card, like
                                        // Groups and Insights, not greyed inside it.
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.headerToContent)
                                        ) {
                                            SectionHeaderV2(
                                                title = stringResource(R.string.home_section_goals),
                                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                                                action = {
                                                    TextButton(onClick = onNavigateToGoals, shapes = ButtonDefaults.shapes()) {
                                                        Text(stringResource(R.string.home_view_all))
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(Dimensions.Icon.small)
                                                        )
                                                    }
                                                }
                                            )
                                            com.pennywiseai.tracker.presentation.goals.GoalsHomeCard(
                                                goals = goals,
                                                onOpenGoal = onGoalClick,
                                                showHeader = false,
                                                blurEffects = blurEffects,
                                                hazeState = hazeStateBanner,
                                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.LOANS -> {
                            // 2.5. Loans Summary — only when active loans exist
                            uiState.loanSummary?.let { summary ->
                                item(key = section.name) {
                                    val visible = remember { mutableStateOf(hasAnimated) }
                                    LaunchedEffect(Unit) {
                                        if (!visible.value) { delay(delayMs); visible.value = true }
                                    }
                                    AnimatedVisibility(
                                        visible = visible.value,
                                        enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                            initialOffsetY = { slideOffsetPx },
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                    ) {
                                        // Cashiro's Lent / Borrowed card: header-less, the whole card
                                        // opens Loans, or the one loan when there's only one.
                                        val onlyLoan = summary.activeLoans.singleOrNull()
                                        LendBorrowCard(
                                            summary = summary,
                                            currency = summary.firstCurrency,
                                            onClick = if (onlyLoan != null) ({ onLoanClick(onlyLoan.id) }) else onNavigateToLoans,
                                            blurEffects = blurEffects,
                                            hazeState = hazeStateBanner,
                                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                                        )
                                    }
                                }
                            }
                        }
                        HomeSection.SPLIT_GROUPS -> {
                            // People groups to split bills with; absent until one exists.
                            if (splitGroups.isNotEmpty()) {
                                item(key = section.name) {
                                    val visible = remember { mutableStateOf(hasAnimated) }
                                    LaunchedEffect(Unit) {
                                        if (!visible.value) { delay(delayMs); visible.value = true }
                                    }
                                    AnimatedVisibility(
                                        visible = visible.value,
                                        enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                            initialOffsetY = { slideOffsetPx },
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                    ) {
                                        com.pennywiseai.tracker.presentation.split.HomeSplitGroupsCard(
                                            summaries = splitGroups,
                                            onOpenGroup = onPeopleGroupClick,
                                            onViewAll = onNavigateToPeopleGroups,
                                        )
                                    }
                                }
                            }
                        }
                        HomeSection.REIMBURSEMENTS -> {
                            // Money still to be paid back (#1725); absent when nothing is waiting.
                            if (pendingReimbursements.isNotEmpty()) {
                                item(key = section.name) {
                                    StaggeredEntrance(delayMs = delayMs, skip = hasAnimated) {
                                        HomeReimbursementsSection(
                                            pending = pendingReimbursements,
                                            onNavigateToReimbursements = onNavigateToReimbursements,
                                            blurEffects = blurEffects,
                                            hazeState = hazeStateBanner,
                                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                                        )
                                    }
                                }
                            }
                        }
                        HomeSection.GROUPS -> {
                            // 2.5. Groups section (#664) — a horizontal rail of the user's
                            // transaction groups, absent entirely when none exist so Home
                            // stays uncluttered for everyone else. Discovery was the ask:
                            // groups only surfaced via Settings or a group card that happened
                            // to have recent activity.
                            if (groupSummaries.isNotEmpty()) {
                                item(key = section.name) {
                                    val visible = remember { mutableStateOf(hasAnimated) }
                                    LaunchedEffect(Unit) {
                                        if (!visible.value) { delay(delayMs); visible.value = true }
                                    }
                                    AnimatedVisibility(
                                        visible = visible.value,
                                        enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                            initialOffsetY = { slideOffsetPx },
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.headerToContent)
                                        ) {
                                            SectionHeaderV2(
                                                title = stringResource(R.string.home_section_groups),
                                                modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                                                action = {
                                                    TextButton(onClick = onNavigateToTransactionGroups, shapes = ButtonDefaults.shapes()) {
                                                        Text(stringResource(R.string.home_view_all))
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(Dimensions.Icon.small)
                                                        )
                                                    }
                                                }
                                            )
                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = Dimensions.Padding.content),
                                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                            ) {
                                                val groupLines = groupSummaries.maxOfOrNull(::homeGroupAmountLines) ?: 1
                                                items(groupSummaries, key = { it.group.id }) { summary ->
                                                    HomeGroupCard(
                                                        summary = summary,
                                                        onClick = { onGroupClick(summary.group.id) },
                                                        amountLineSlots = groupLines
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.RECENT_TRANSACTIONS -> {
                            // 3. Recent Transactions — Cashiro's block: the "Recent" header
                            // sits flush on a short grouped list, with a small "View All"
                            // pill beneath it, all in one item so no list gap splits them.
                            item(key = section.name) {
                                val visible = remember { mutableStateOf(hasAnimated) }
                                LaunchedEffect(Unit) {
                                    if (!visible.value) { delay(delayMs); visible.value = true }
                                }
                                AnimatedVisibility(
                                    visible = visible.value,
                                    enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                        initialOffsetY = { slideOffsetPx },
                                        animationSpec = motion.defaultSpatialSpec()
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        RecentSectionHeader(onSearchClick = onNavigateToTransactionsWithSearch)
                                        when {
                                            uiState.isLoading -> Column(
                                                verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
                                            ) {
                                                repeat(HOME_RECENT_SKELETON_ROWS) { row ->
                                                    TransactionItemSkeleton(
                                                        dense = true,
                                                        position = ListItemPosition.from(row, HOME_RECENT_SKELETON_ROWS)
                                                    )
                                                }
                                            }
                                            // The card above asks for SMS access and has the button: don't ask twice.
                                            uiState.recentItems.isEmpty() && !smsAccess.granted -> PennyWiseEmptyState(
                                                icon = Iconax.Receipt1,
                                                headline = stringResource(R.string.home_empty_headline),
                                                description = stringResource(R.string.sms_access_empty_body)
                                            )
                                            uiState.recentItems.isEmpty() -> PennyWiseEmptyState(
                                                icon = Iconax.Sync,
                                                headline = stringResource(R.string.home_empty_headline),
                                                description = stringResource(R.string.home_empty_description),
                                                actionLabel = stringResource(R.string.home_empty_action),
                                                onAction = { viewModel.scanSmsMessages() },
                                                ghostContent = {
                                                    Column(
                                                        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
                                                    ) {
                                                        repeat(HOME_RECENT_SKELETON_ROWS) {
                                                            TransactionItemSkeleton()
                                                        }
                                                    }
                                                }
                                            )
                                            else -> {
                                                val profileAccountKeys = remember(uiState.accountBalances) {
                                                    buildProfileAccountKeys(uiState.accountBalances)
                                                }
                                                val accountAliases = remember(uiState.accountBalances, uiState.creditCards, uiState.loanAccounts) {
                                                    (uiState.accountBalances + uiState.creditCards + uiState.loanAccounts).aliasesByKey()
                                                }
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
                                                ) {
                                                    val items = uiState.recentItems
                                                    items.forEachIndexed { index, item ->
                                                        val position = ListItemPosition.from(index, items.size)
                                                        when (item) {
                                                            is HomeRecentItem.SingleTransaction -> TransactionItem(
                                                                transaction = item.transaction,
                                                                convertedAmount = item.convertedAmount,
                                                                splitCount = splitCounts[item.transaction.id] ?: 0,
                                                                displayCurrency = if (uiState.isUnifiedMode) uiState.selectedCurrency else null,
                                                                showTypeLabel = false,
                                                                listItemPosition = position,
                                                                dense = true,
                                                                profileAccountKeys = profileAccountKeys,
                                                                accountAliases = accountAliases,
                                                                onClick = { onTransactionClick(item.transaction.id) }
                                                            )
                                                            is HomeRecentItem.GroupItem -> GroupCard(
                                                                group = item.group,
                                                                transactions = item.transactions,
                                                                convertedAmounts = item.convertedAmounts,
                                                                displayCurrency = if (uiState.isUnifiedMode) uiState.selectedCurrency else null,
                                                                listItemPosition = position,
                                                                dense = true,
                                                                onClick = { onGroupClick(item.group.id) }
                                                            )
                                                        }
                                                    }
                                                }
                                                ViewAllPill(
                                                    onClick = onNavigateToTransactions,
                                                    blurEffects = blurEffects
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.ACCOUNTS -> {
                            // 4. Account Carousel
                            if (uiState.creditCards.isNotEmpty() || uiState.accountBalances.isNotEmpty()) {
                                item(key = section.name) {
                                    val visible = remember { mutableStateOf(hasAnimated) }
                                    LaunchedEffect(Unit) {
                                        if (!visible.value) { delay(delayMs); visible.value = true }
                                    }
                                    AnimatedVisibility(
                                        visible = visible.value,
                                        enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                            initialOffsetY = { slideOffsetPx },
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                    ) {
                                        // No section header: like Cashiro, the account card sits
                                        // straight under the summary — its logo, "BANK ••1234" and
                                        // "View details" pill already say what it is. The old
                                        // "Manage" link moved to the More-options sheet.
                                        AccountCarousel(
                                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                                            bankAccounts = uiState.accountBalances,
                                            creditCards = uiState.creditCards,
                                            onAccountClick = onAccountClick,
                                            isUnifiedMode = uiState.isUnifiedMode,
                                            selectedCurrency = uiState.selectedCurrency,
                                            blurEffects = blurEffects,
                                            hazeState = hazeStateBanner,
                                            isAmountHidden = uiState.isBalanceHidden,
                                            onToggleAmountsHidden = { viewModel.toggleBalanceVisibility() }
                                        )
                                    }
                                }
                                // The cards' unused limit, per currency (#1393), under the cards. No item
                                // without one: an empty item still leaves a gap in the list.
                                if (uiState.creditCards.any(CardTotals::hasLimit)) item(key = "unused_card_limit") {
                                    HomeUnusedCardLimitRow(
                                        creditCards = uiState.creditCards,
                                        onOpen = onNavigateToManageAccounts,
                                        blurEffects = blurEffects,
                                        hazeState = hazeStateBanner,
                                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                                    )
                                }
                            }
                        }
                        HomeSection.SUBSCRIPTIONS -> {
                            // 5. Upcoming Subscriptions Alert
                            if (uiState.upcomingSubscriptions.isNotEmpty()) {
                                item(key = section.name) {
                                    val visible = remember { mutableStateOf(hasAnimated) }
                                    LaunchedEffect(Unit) {
                                        if (!visible.value) { delay(delayMs); visible.value = true }
                                    }
                                    AnimatedVisibility(
                                        visible = visible.value,
                                        enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                            initialOffsetY = { slideOffsetPx },
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                    ) {
                                        // Header-less, as in Cashiro: the card states its own count
                                        // and total, and tapping anywhere on it opens Subscriptions.
                                        Box(modifier = Modifier.padding(horizontal = Dimensions.Padding.content)) {
                                            UpcomingSubscriptionsCard(
                                                subscriptions = uiState.upcomingSubscriptions,
                                                nextDue = uiState.nextDueSubscriptions,
                                                onBillClick = onBillClick,
                                                totalAmount = uiState.upcomingSubscriptionsTotal,
                                                totalByCurrency = uiState.upcomingSubscriptionsByCurrency,
                                                isUnified = uiState.isUnifiedMode,
                                                currency = uiState.selectedCurrency,
                                                onClick = onNavigateToSubscriptions,
                                                blurEffects = blurEffects,
                                                hazeState = hazeStateBanner
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.MONEY_IN_MOTION -> {
                            // Credit / invested / transferred: money outside net cash flow.
                            // Reference detail, so a late, hideable section rather than a fixed
                            // card above the decision cards. Absent on dormant months: skipped
                            // as an item (not drawn empty), so it leaves no list gap. When card
                            // spend counts as expense (#705) it's already in "Spent this month",
                            // so it's left out of this "outside cash flow" card.
                            val cashFlowCreditCard =
                                if (uiState.countCreditCardAsExpense) BigDecimal.ZERO else uiState.currentMonthCreditCard
                            if (cashFlowHasChannels(cashFlowCreditCard, uiState.currentMonthInvestment, uiState.currentMonthTransfer)) item(key = section.name) {
                                val visible = remember { mutableStateOf(hasAnimated) }
                                LaunchedEffect(Unit) {
                                    if (!visible.value) { delay(delayMs); visible.value = true }
                                }
                                AnimatedVisibility(
                                    visible = visible.value,
                                    enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                        initialOffsetY = { slideOffsetPx },
                                        animationSpec = motion.defaultSpatialSpec()
                                    )
                                ) {
                                    CashFlowCard(
                                        currency = uiState.selectedCurrency,
                                        creditCardSpend = cashFlowCreditCard,
                                        investments = uiState.currentMonthInvestment,
                                        transfers = uiState.currentMonthTransfer,
                                        isBalanceHidden = uiState.isBalanceHidden,
                                        onToggleBalanceVisibility = { viewModel.toggleBalanceVisibility() },
                                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                                        blurEffects = blurEffects,
                                        hazeState = hazeStateBanner,
                                        onOpenChannel = openFigureRows
                                    )
                                }
                            }
                        }
                        HomeSection.ACTIVITY -> {
                            // 6. Heatmap Widget
                            item(key = section.name) {
                                val visible = remember { mutableStateOf(hasAnimated) }
                                LaunchedEffect(Unit) {
                                    if (!visible.value) { delay(delayMs); visible.value = true }
                                }
                                AnimatedVisibility(
                                    visible = visible.value,
                                    enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(
                                        initialOffsetY = { slideOffsetPx },
                                        animationSpec = motion.defaultSpatialSpec()
                                    )
                                ) {
                                    // No section header, as in Cashiro: the card names itself
                                    // and carries its own Less/More key.
                                    com.pennywiseai.tracker.ui.components.cards.HeatmapWidget(
                                        transactionHeatmap = uiState.transactionHeatmap,
                                        title = stringResource(R.string.home_section_activity),
                                        onOpenCalendar = onNavigateToCalendar,
                                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                                        blurEffects = blurEffects,
                                        hazeState = hazeStateBanner
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val scanTransition = rememberInfiniteTransition(label = "scan")
            val continuousRotation by scanTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "scan_rotation"
            )
            val scanRotation = if (uiState.isScanning) continuousRotation else 0f

            // FABs - Direct access (no speed dial). A small Sync FAB stacked above
            // the large primary Add FAB. The stack hides while scrolling down and is back
            // on any scroll up, at the top and at the end, where the list's bottom
            // padding (homeListBottomPadding) keeps the last card clear of it.
            val showFabStack by rememberFabStackVisible(lazyListState)
            AnimatedVisibility(
                visible = showFabStack,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = Dimensions.Padding.content,
                        bottom = homeFabStackBottomPadding(paddingValues.calculateBottomPadding())
                    ),
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(HomeFabStackGap),
                    horizontalAlignment = Alignment.End
                ) {
                    // Sync FAB (top, small). Single tap: incremental scan, long press:
                    // full resync.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        // Hint for long-press functionality - only show for new users (no transactions yet)
                        if (uiState.recentItems.isEmpty() && !uiState.isLoading) {
                            Text(
                                text = stringResource(R.string.home_fab_sync_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            modifier = Modifier
                                // The spotlight tutorial points at the scan action, so it
                                // follows the Sync FAB to its new position.
                                .spotlightTarget(onFabPositioned)
                                .size(Dimensions.Component.iconButton)
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onTap = { viewModel.scanSmsMessages() },
                                        onLongPress = {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            showFullResyncDialog = true
                                        }
                                    )
                                },
                            shape = FloatingActionButtonDefaults.shape,
                            color = pennyWiseFabContainerColor,
                            shadowElevation = Dimensions.Elevation.fab,
                            tonalElevation = Dimensions.Elevation.fab,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Iconax.Sync,
                                    contentDescription = stringResource(R.string.home_fab_sync),
                                    modifier = Modifier
                                        .size(Dimensions.Icon.inline)
                                        .then(if (uiState.isScanning) Modifier.rotate(scanRotation) else Modifier),
                                    tint = pennyWiseFabContentColor
                                )
                            }
                        }
                    }

                    // Add FAB (bottom, large, primary)
                    FloatingActionButton(
                        onClick = onNavigateToAddScreen,
                        containerColor = pennyWiseFabContainerColor,
                        contentColor = pennyWiseFabContentColor
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.home_fab_add)
                        )
                    }
                }
            }

            if (confirmRebuild) {
                PennyWiseConfirmDialog(
                    title = stringResource(R.string.home_resync_rebuild_confirm_title),
                    message = stringResource(R.string.home_resync_rebuild_confirm_body),
                    confirmLabel = stringResource(R.string.home_resync_rebuild_confirm_action),
                    onConfirm = {
                        confirmRebuild = false
                        viewModel.scanSmsMessages(forceResync = true)
                    },
                    dismissLabel = stringResource(R.string.home_cancel),
                    onDismiss = { confirmRebuild = false },
                    icon = Iconax.Sync,
                    destructive = true,
                )
            }

            // Full Resync Confirmation Dialog
            if (showFullResyncDialog) {
                // A sheet of the two ways to re-read, as upstream (#1592), on our chrome.
                PennyWiseFormSheet(
                    onDismissRequest = { showFullResyncDialog = false },
                    title = stringResource(R.string.home_resync_title),
                    actions = {
                        TextButton(
                            onClick = { dismiss() },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.home_cancel))
                        }
                    },
                ) {
                        // Two ways to re-read: the gentle one first, since a full rebuild
                        // resets edits to SMS transactions.
                        GroupedList {
                            ResyncOption(
                                title = stringResource(R.string.home_resync_scan_again),
                                description = stringResource(R.string.home_resync_scan_again_desc),
                                position = ListItemPosition.Top,
                                onClick = {
                                    showFullResyncDialog = false
                                    viewModel.scanSmsMessages(rescanAll = true)
                                }
                            )
                            ResyncOption(
                                title = stringResource(R.string.home_resync_rebuild),
                                description = stringResource(R.string.home_resync_rebuild_desc),
                                position = ListItemPosition.Bottom,
                                // A rebuild resets edits and can't be undone, so it asks again (#1555).
                                onClick = {
                                    showFullResyncDialog = false
                                    confirmRebuild = true
                                }
                            )
                        }
                }
            }

            // SMS Parsing Progress Dialog
            SmsParsingProgressDialog(
                isVisible = uiState.isScanning,
                workInfo = smsScanWorkInfo,
                onDismiss = { viewModel.cancelSmsScan() },
                onCancel = { viewModel.cancelSmsScan() }
            )

            // Breakdown Dialog
            if (uiState.showBreakdownDialog) {
                BreakdownDialog(
                    currentMonthIncome = uiState.currentMonthIncome,
                    currentMonthExpenses = uiState.currentMonthExpenses,
                    currentMonthTotal = uiState.currentMonthTotal,
                    lastMonthIncome = uiState.lastMonthIncome,
                    lastMonthExpenses = uiState.lastMonthExpenses,
                    lastMonthTotal = uiState.lastMonthTotal,
                    currency = uiState.selectedCurrency,
                    onDismiss = { viewModel.hideBreakdownDialog() }
                )
            }
        }

        // "More options": Cashiro's bottom sheet of rounded rows.
        if (showMenuSheet) {
            val versionName = remember {
                try {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                } catch (_: Exception) {
                    null
                }
            }
            HomeOptionsMenu(
                blurEffects = blurEffects,
                versionName = versionName,
                showBannerImage = uiState.showHomeBanner,
                onShowBannerImageChange = viewModel::setShowHomeBanner,
                onDismiss = { showMenuSheet = false },
                onInsights = { showMenuSheet = false; onNavigateToInsights() },
                onReview = { showMenuSheet = false; onNavigateToReview(ReviewKind.MONTH) },
                onAchievements = { showMenuSheet = false; onNavigateToAchievements() },
                onShareCard = { showMenuSheet = false; onNavigateToShareStudio() },
                onSettings = { showMenuSheet = false; onNavigateToSettings() },
                onManageAccounts = { showMenuSheet = false; onNavigateToManageAccounts() },
                onEditHome = { showMenuSheet = false; showEditWidgetsSheet = true },
                onReadMessagesAgain = { showMenuSheet = false; showFullResyncDialog = true },
            )
        }
    }

    if (showCurrencySheet) {
        HomeCurrencySheet(
            selected = uiState.selectedCurrency,
            currencies = uiState.availableCurrencies,
            onSelect = {
                viewModel.selectCurrency(it)
                showCurrencySheet = false
            },
            onDismiss = { showCurrencySheet = false },
        )
    }

    // Hiding amounts closes the guess: its gap and grading would still give the figure away.
    LaunchedEffect(AmountPrivacy.hidden) { if (AmountPrivacy.hidden) viewModel.closeWeeklyGuess() }
    guessSheet?.takeUnless { AmountPrivacy.hidden }?.let { sheet ->
        WeeklyGuessSheet(
            sheet = sheet,
            onLockIn = viewModel::lockInWeeklyGuess,
            onSeeWeek = {
                viewModel.closeWeeklyGuess()
                onNavigateToWeekReview(sheet.question.weekStart)
            },
            onCelebrated = viewModel::onWeeklyGuessCelebrated,
            onDismiss = viewModel::closeWeeklyGuess,
        )
    }

    safeToSpend?.takeIf { showSafeToSpendSheet }?.let { state ->
        SafeToSpendSheet(
            state = state,
            onSetIncluded = viewModel::setSafeToSpendAccountIncluded,
            onOpenCard = { card ->
                showSafeToSpendSheet = false
                onAccountClick(card.bankName, card.accountLast4)
            },
            onDismiss = { showSafeToSpendSheet = false }
        )
    }

    // Stopping ends the trip now and can't be undone, so it asks first. A trip that ended by time
    // behind the dialog has no chip any more and the dialog goes with it.
    groupSummaries.firstOrNull { it.group.id == stopTripId && it.group.id == runningTrip?.group?.id }?.let { trip ->
        PennyWiseConfirmDialog(
            title = stringResource(R.string.trip_stop_confirm_title, trip.group.name),
            message = stringResource(R.string.trip_stop_confirm_message),
            confirmLabel = stringResource(R.string.trip_stop),
            onConfirm = { viewModel.stopTrip(trip.group.id); stopTripId = null },
            dismissLabel = stringResource(R.string.group_cancel),
            onDismiss = { stopTripId = null },
        )
    }

    // An app update's sheet and restart wait while one of these is open (Restart would drop it).
    val overlayOpen = showMenuSheet || showEditWidgetsSheet || showFullResyncDialog || confirmRebuild || showCurrencySheet ||
        showSafeToSpendSheet || guessSheet != null || stopTripId != null || uiState.isScanning
    DisposableEffect(overlayOpen) {
        onOverlayChange(overlayOpen)
        onDispose { onOverlayChange(false) }
    }

    // Edit home screen sheet (#770). Every change persists immediately — no Save.
    if (showEditWidgetsSheet) {
        EditHomeSectionsSheet(
            homeSectionLayout = homeSectionLayout,
            onDismiss = { showEditWidgetsSheet = false },
            onMoveSection = viewModel::moveHomeSection,
            onReorderSections = viewModel::reorderHomeSections,
            onSetSectionVisible = viewModel::setHomeSectionVisible,
            shortcuts = homeShortcuts,
            onEditShortcuts = viewModel::editHomeShortcuts
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BreakdownDialog(
    currentMonthIncome: BigDecimal,
    currentMonthExpenses: BigDecimal,
    currentMonthTotal: BigDecimal,
    lastMonthIncome: BigDecimal,
    lastMonthExpenses: BigDecimal,
    lastMonthTotal: BigDecimal,
    currency: String,
    onDismiss: () -> Unit
) {
    val now = LocalDate.now()
    val monthName = { m: java.time.Month -> m.getDisplayName(java.time.format.TextStyle.FULL, AppDates.locale()) }
    val currentPeriod = stringResource(R.string.home_breakdown_period, monthName(now.month), now.dayOfMonth)
    val lastMonth = now.minusMonths(1)
    val lastPeriod = stringResource(R.string.home_breakdown_period, monthName(lastMonth.month), now.dayOfMonth)

    PennyWiseAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_breakdown_title)) },
        text = {
            // Period blocks are the unit of meaning here, so the gap *between*
            // blocks (lg) is larger than the gap between a block's own rows.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                BreakdownPeriod(
                    period = currentPeriod,
                    income = currentMonthIncome,
                    expenses = currentMonthExpenses,
                    net = currentMonthTotal,
                    currency = currency
                )
                BreakdownPeriod(
                    period = lastPeriod,
                    income = lastMonthIncome,
                    expenses = lastMonthExpenses,
                    net = lastMonthTotal,
                    currency = currency
                )
                Text(
                    text = stringResource(R.string.home_breakdown_formula),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.home_close))
            }
        }
    )
}

/** One period's income / expenses / net block inside [BreakdownDialog]. */
@Composable
private fun BreakdownPeriod(
    period: String,
    income: BigDecimal,
    expenses: BigDecimal,
    net: BigDecimal,
    currency: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = period,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        GroupedList {
            BreakdownRow(
                label = stringResource(R.string.home_breakdown_income),
                amount = income,
                sign = "+",
                color = MaterialTheme.colorScheme.income,
                position = ListItemPosition.Top,
                currency = currency
            )
            BreakdownRow(
                label = stringResource(R.string.home_breakdown_expenses),
                amount = expenses,
                sign = "-",
                color = MaterialTheme.colorScheme.spending,
                position = ListItemPosition.Middle,
                currency = currency
            )
            BreakdownRow(
                label = stringResource(R.string.home_breakdown_net_worth),
                amount = net,
                sign = if (net >= BigDecimal.ZERO) "+" else "-",
                // A negative net is a problem, so it is red whatever "Red for spending" says.
                color = if (net >= BigDecimal.ZERO) MaterialTheme.colorScheme.income else MaterialTheme.colorScheme.expense,
                position = ListItemPosition.Bottom,
                isBold = true,
                currency = currency
            )
        }
    }
}

@Composable
private fun BreakdownRow(
    label: String,
    amount: BigDecimal,
    sign: String,
    color: Color,
    position: ListItemPosition,
    currency: String,
    isBold: Boolean = false
) {
    GroupedRow(position = position, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        AmountText(
            text = CurrencyFormatter.signed(sign, CurrencyFormatter.formatCurrency(amount.abs(), currency)),
            style = PennyWiseText.amountRow,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = color,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * "2 active subscriptions · ₹198 / month" with the brands' logos stacked on
 * the right — Cashiro's subscriptions card. It opens the Subscriptions screen, so it
 * needs no section header or "View" link of its own; the next few bills under the
 * total ([nextDue]) each open their own.
 *
 * The total is never summed across currencies: unified mode shows the single
 * converted figure, native mode lists one figure per currency.
 */
@Composable
internal fun UpcomingSubscriptionsCard(
    subscriptions: List<SubscriptionEntity>,
    totalAmount: BigDecimal,
    totalByCurrency: Map<String, com.pennywiseai.tracker.utils.Money> = emptyMap(),
    nextDue: List<SubscriptionEntity> = emptyList(),
    onBillClick: (Long) -> Unit = {},
    isUnified: Boolean = false,
    currency: String,
    onClick: () -> Unit = {},
    blurEffects: Boolean = false,
    hazeState: HazeState? = null
) {
    val baseColor = MaterialTheme.colorScheme.surfaceContainerLow

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        // Cashiro's very round (48dp, so effectively pill-ended) card.
        shape = RoundedCornerShape(Spacing.xxl),
        blurEffects = blurEffects,
        hazeState = hazeState,
        tint = baseColor,
        contentPadding = Dimensions.Padding.content
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = Spacing.smd)
            ) {
                Text(
                    text = pluralStringResource(
                        R.plurals.home_active_subscriptions,
                        subscriptions.size,
                        subscriptions.size
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = Dimensions.Alpha.subtitle)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        // Unified mode: one converted figure. Native mode:
                        // per-currency ("₹499 · $10") so a mixed set isn't summed
                        // into a mislabel.
                        text = if (isUnified) {
                            CurrencyFormatter.formatCurrency(totalAmount, currency)
                        } else {
                            CurrencyFormatter.formatByCurrency(
                                totalByCurrency,
                                fallbackCurrency = currency
                            )
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        // A mixed-currency list can be long; let it wrap rather
                        // than shove the unit off the card.
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = stringResource(R.string.home_subscriptions_per_month),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = Dimensions.Alpha.subtitle),
                        modifier = Modifier.padding(bottom = Spacing.xxs)
                    )
                }
            }

            if (subscriptions.isNotEmpty()) {
                SubscriptionIconsStack(
                    subscriptions = subscriptions,
                    iconSize = SUBSCRIPTION_ICON_SIZE,
                    maxIcons = SUBSCRIPTION_STACK_MAX,
                    modifier = Modifier.padding(start = Spacing.sm, end = Spacing.sm),
                    borderColor = baseColor
                )
            } else {
                Icon(
                    imageVector = Iconax.Calendar,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Dimensions.Icon.medium)
                )
            }
        }
        if (nextDue.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            nextDue.forEach { bill -> UpcomingBillRow(bill = bill, onClick = { onBillClick(bill.id) }) }
        }
    }
}

/** One of the next bills on the card: its name, when it is due and what it costs. Opens that bill. */
@Composable
private fun UpcomingBillRow(bill: SubscriptionEntity, onClick: () -> Unit) {
    val date = bill.nextPaymentDate ?: return
    val days = ChronoUnit.DAYS.between(LocalDate.now(), date).toInt()
    val due = when {
        days < 0 -> stringResource(R.string.home_subscriptions_due_overdue)
        days == 0 -> stringResource(R.string.home_subscriptions_due_today)
        days == 1 -> stringResource(R.string.home_subscriptions_due_tomorrow)
        else -> pluralStringResource(R.plurals.home_subscriptions_due_in_days, days, days)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = Dimensions.Component.minTouchTarget)
            .padding(horizontal = Spacing.smd, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = bill.merchantName.withoutLeadingSymbols(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = due,
            style = MaterialTheme.typography.bodySmall,
            color = if (days < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        AmountText(
            text = CurrencyFormatter.formatCurrency(bill.amount, bill.currency),
            style = PennyWiseText.amountRow,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Cashiro's Lent / Borrowed card (`LendBorrowCard`): two tonal tiles side by
 * side, each with a small arrow badge, the label, the remaining amount and the
 * people it is with as an overlapping avatar stack. The whole card opens Loans.
 *
 * Each tile shows one total per currency, never converted or added across
 * currencies (the ViewModel orders them, [currency] first); [currency] is also
 * what a side with nothing open shows its zero in.
 */
@Composable
internal fun LendBorrowCard(
    summary: LoanSummary,
    currency: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    blurEffects: Boolean = false,
    hazeState: HazeState? = null
) {
    // Two tiles side by side on the page, each its own card: a grey card
    // around two tinted tiles was a card inside a card.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        LendBorrowTile(
            // The same names as the Loans header, not the per-loan "Lent" (#406).
            label = stringResource(R.string.home_loans_label_owed_to_you),
            amounts = summary.owedToYou,
            people = summary.lentPeople,
            currency = currency,
            // Semantic, not palette accents: primary/secondary turned the two
            // tiles white and grey on monochrome themes, as if one were disabled.
            color = MaterialTheme.colorScheme.income,
            icon = Icons.Rounded.ArrowUpward,
            onClick = onClick,
            blurEffects = blurEffects,
            hazeState = hazeState,
            modifier = Modifier.weight(1f),
        )
        LendBorrowTile(
            label = stringResource(R.string.home_loans_label_you_owe),
            amounts = summary.youOwe,
            people = summary.borrowedPeople,
            currency = currency,
            // What you owe: the debt colour used on Loans, Contacts and Accounts.
            color = MaterialTheme.colorScheme.debt,
            icon = Icons.Rounded.ArrowDownward,
            onClick = onClick,
            blurEffects = blurEffects,
            hazeState = hazeState,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun LendBorrowTile(
    label: String,
    amounts: List<Money>,
    currency: String,
    people: List<LoanPerson>,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    blurEffects: Boolean,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
) {
    val tileColor = color.copy(alpha = LEND_BORROW_TILE_ALPHA)
    // Cashiro tints the amount and arrow with the tile's own colour; nudge it
    // until it reads on the tile (a dark primary would otherwise vanish).
    val scheme = MaterialTheme.colorScheme
    val accent = remember(color, scheme.surfaceContainerLow, scheme.onSurface) {
        color.legibleOn(
            background = tileColor.compositeOver(scheme.surfaceContainerLow),
            towards = scheme.onSurface,
        )
    }
    val lines = lendBorrowLines(amounts, currency, AmountPrivacy.hidden)
    // Above 1x font size the usual floor (in sp) grows too and a long figure would clip in a
    // half-width tile: keep it where it is at 1x, as the selection bar does.
    val fontScale = LocalDensity.current.fontScale
    val floor = if (fontScale > 1f) PennyWiseText.autoSizeFloor / fontScale else TextUnit.Unspecified
    GlassCard(
        modifier = modifier.fillMaxHeight(),
        onClick = onClick,
        shape = RoundedCornerShape(LEND_BORROW_CARD_RADIUS),
        blurEffects = blurEffects,
        hazeState = hazeState,
        // The direction wash is the card's own fill, not a tile on a card.
        tint = tileColor.compositeOver(scheme.surfaceContainerLow),
        contentPadding = Spacing.md,
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Surface(
                    color = color.copy(alpha = LEND_BORROW_TILE_ALPHA),
                    shape = RoundedCornerShape(LEND_BORROW_BADGE_RADIUS),
                    modifier = Modifier.size(Dimensions.Icon.inline)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(Dimensions.Icon.tiny)
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // The first currency as large as a single total; the others a step smaller below it.
            AmountText(
                text = lines.amounts.first(),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = LEND_BORROW_AMOUNT_SIZE),
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                minFontSize = floor,
                modifier = Modifier.fillMaxWidth()
            )
            lines.amounts.drop(1).forEach { line ->
                AmountText(
                    text = line,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    minFontSize = floor,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (lines.more > 0) {
                Text(
                    text = pluralStringResource(R.plurals.home_loans_more_currencies, lines.more, lines.more),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (people.isNotEmpty()) {
                // Takes what height is left, so the faces sit at the bottom of the taller tile too.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    LoanPeopleStack(people = people)
                }
            }
        }
    }
}

/** What a Home loan tile shows: formatted amounts, and how many currencies are left out. */
internal data class LendBorrowLines(val amounts: List<String>, val more: Int)

/**
 * The amount lines of a Home loan tile: zero in [currency] when nothing is open, one line per
 * currency up to [LEND_BORROW_LINES] (the last one becomes "+N more" when there are more), and
 * one mask while amounts are hidden (a mask per currency would still say how many there are).
 */
internal fun lendBorrowLines(amounts: List<Money>, currency: String, hidden: Boolean): LendBorrowLines = when {
    hidden -> LendBorrowLines(listOf(AmountPrivacy.MASK), 0)
    amounts.isEmpty() -> LendBorrowLines(listOf(CurrencyFormatter.formatCurrency(BigDecimal.ZERO, currency, maskIfHidden = false)), 0)
    amounts.size <= LEND_BORROW_LINES -> LendBorrowLines(amounts.map { it.format(maskIfHidden = false) }, 0)
    else -> {
        val shown = amounts.take(LEND_BORROW_LINES - 1)
        LendBorrowLines(shown.map { it.format(maskIfHidden = false) }, amounts.size - shown.size)
    }
}

/** Cashiro's `PersonIconsStack`: up to four overlapping initials avatars, then "+N". */
@Composable
private fun LoanPeopleStack(
    people: List<LoanPerson>,
    modifier: Modifier = Modifier,
) {
    if (people.isEmpty()) return
    val shown = people.take(LOAN_PEOPLE_MAX)
    val remaining = people.size - shown.size
    val circles = shown.size + if (remaining > 0) 1 else 0
    val step = LOAN_PERSON_SIZE * AVATAR_STACK_STEP
    val outer = LOAN_PERSON_SIZE + Spacing.xs
    Box(modifier = modifier.width(step * (circles - 1) + outer)) {
        // Each avatar sits in a ring of the card's surface, so overlaps read as
        // clean cut-outs (as SubscriptionIconsStack); no shadow.
        val ring = MaterialTheme.colorScheme.surfaceContainerLow
        shown.forEachIndexed { index, person ->
            Box(
                modifier = Modifier
                    .offset(x = step * index)
                    .zIndex(index.toFloat())
                    .size(outer)
                    .background(ring, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                IdentityAvatar(
                    name = person.name,
                    size = LOAN_PERSON_SIZE,
                    colorHex = person.colorHex,
                    shape = CircleShape,
                    // Same initials as the Loans screen draws for this person.
                    initials = initialsOf(person.name),
                )
            }
        }
        if (remaining > 0) {
            Box(
                modifier = Modifier
                    .offset(x = step * shown.size)
                    .zIndex(shown.size.toFloat())
                    .size(outer)
                    .background(ring, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(LOAN_PERSON_SIZE)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+$remaining",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/** Logo size on the Home subscriptions card: four side by side still leave the text its room (#507). */
private val SUBSCRIPTION_ICON_SIZE = 26.dp

/** Marks shown before the "+N" bubble: three leaves the next-due line room to read. */
private const val SUBSCRIPTION_STACK_MAX = 3
private val LEND_BORROW_CARD_RADIUS = 32.dp
private val LEND_BORROW_BADGE_RADIUS = 6.dp
private const val LEND_BORROW_TILE_ALPHA = 0.2f
private val LEND_BORROW_AMOUNT_SIZE = 22.sp

/** Amount lines a Home loan tile has room for, counting the "+N more" line. */
private const val LEND_BORROW_LINES = 3
private val LOAN_PERSON_SIZE = 24.dp
private const val LOAN_PEOPLE_MAX = 4

/**
 * Cashiro's "Recent" header: a `titleSmall` semibold title in the accent colour,
 * inset to line up with the row content below, and a plain Search text button.
 */
@Composable
private fun RecentSectionHeader(
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Spacing.md, end = Spacing.sm)
            .semantics { heading() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.home_recent_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onSearchClick) {
            Icon(
                imageVector = Iconax.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(Dimensions.Icon.small)
            )
            Spacer(modifier = Modifier.width(Spacing.xs))
            Text(stringResource(R.string.txn_list_search))
        }
    }
}

/**
 * Cashiro's small centred "View All" pill under the Recent list: 26dp tall,
 * `bodySmall` in the accent colour. The touch target is still padded out to
 * the 48dp minimum, which also supplies the gap above the pill.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewAllPill(
    onClick: () -> Unit,
    blurEffects: Boolean,
    modifier: Modifier = Modifier
) {
    val baseColor = MaterialTheme.colorScheme.surfaceContainerLow
    Surface(
        onClick = onClick,
        modifier = modifier
            // The 48dp touch target pads above and below the pill; drop the
            // padding below from the layout so nothing trails the pill, as in
            // Cashiro (touches there still reach it through the padding above).
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val trailing = ((placeable.height - VIEW_ALL_PILL_HEIGHT.roundToPx()) / 2)
                    .coerceAtLeast(0)
                layout(placeable.width, placeable.height - trailing) {
                    placeable.place(0, 0)
                }
            }
            .minimumInteractiveComponentSize()
            .height(VIEW_ALL_PILL_HEIGHT),
        shape = RoundedCornerShape(Dimensions.Glass.heroRadius),
        // Over the translucent banner a solid pill would look pasted on.
        color = if (blurEffects) baseColor.copy(alpha = VIEW_ALL_PILL_GLASS_ALPHA) else baseColor,
        contentColor = MaterialTheme.colorScheme.primary
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.home_view_all),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = Spacing.md)
            )
        }
    }
}

/** Skeleton rows shown while Home's Recent list loads (it holds three). */
private const val HOME_RECENT_SKELETON_ROWS = 3
private val VIEW_ALL_PILL_HEIGHT = 26.dp
private const val VIEW_ALL_PILL_GLASS_ALPHA = 0.7f

/**
 * A 40dp round button for the compact Home bar (the "…" menu). The touch
 * target is still padded out to the 48dp minimum.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeBarCircleButton(
    onClick: () -> Unit,
    containerColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(Dimensions.Component.iconButton)
            .clip(CircleShape)
            .background(color = containerColor, shape = CircleShape)
            .clickable(onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center
    ) { content() }
}

/**
 * The Home "More options" sheet, as Cashiro's: a bottom sheet titled "More
 * options" whose entries are rounded `surfaceContainerLow` rows (2dp gutter),
 * ending with the "Show Banner Image" switch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeOptionsMenu(
    blurEffects: Boolean,
    versionName: String?,
    showBannerImage: Boolean,
    onShowBannerImageChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onInsights: () -> Unit,
    onReview: () -> Unit,
    onAchievements: () -> Unit,
    onShareCard: () -> Unit,
    onSettings: () -> Unit,
    onManageAccounts: () -> Unit,
    onEditHome: () -> Unit,
    onReadMessagesAgain: () -> Unit,
) {
    com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        HomeOptionsMenuContent(
            versionName = versionName,
            showBannerImage = showBannerImage,
            onShowBannerImageChange = onShowBannerImageChange,
            onInsights = onInsights,
            onReview = onReview,
            onAchievements = onAchievements,
            onShareCard = onShareCard,
            onSettings = onSettings,
            onManageAccounts = onManageAccounts,
            onEditHome = onEditHome,
            onReadMessagesAgain = onReadMessagesAgain,
        )
    }
}

/**
 * The rows of Home's "More options" sheet. Every icon is an Iconax bold (filled) glyph
 * so the list reads as one set; kept apart from the sheet so a visual test can draw it.
 */
@Composable
internal fun HomeOptionsMenuContent(
    versionName: String?,
    showBannerImage: Boolean,
    onShowBannerImageChange: (Boolean) -> Unit,
    onInsights: () -> Unit,
    onReview: () -> Unit,
    onAchievements: () -> Unit,
    onShareCard: () -> Unit,
    onSettings: () -> Unit,
    onManageAccounts: () -> Unit,
    onEditHome: () -> Unit,
    onReadMessagesAgain: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimensions.Padding.content)
            .padding(bottom = Spacing.md)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
    ) {
        Text(
            text = stringResource(R.string.home_menu_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Spacing.md),
        )
        HomeMenuItem(stringResource(R.string.insights_title), onInsights, position = ListItemPosition.Top) {
            Icon(Iconax.StatusUp, contentDescription = null)
        }
        HomeMenuItem(stringResource(R.string.review_title), onReview, position = ListItemPosition.Middle) {
            Icon(Iconax.Calendar, contentDescription = null)
        }
        HomeMenuItem(stringResource(R.string.achievements_title), onAchievements, position = ListItemPosition.Middle) {
            Icon(Iconax.MedalStar, contentDescription = null)
        }
        HomeMenuItem(stringResource(R.string.home_menu_share_card), onShareCard, position = ListItemPosition.Middle) {
            Icon(Iconax.ExportArrow01, contentDescription = null)
        }
        HomeMenuItem(stringResource(R.string.home_menu_settings), onSettings, position = ListItemPosition.Middle) {
            Icon(Iconax.Setting2, contentDescription = null)
        }
        HomeMenuItem(stringResource(R.string.settings_manage_accounts_title), onManageAccounts, position = ListItemPosition.Middle) {
            Icon(Iconax.Wallet3, contentDescription = null)
        }
        HomeMenuItem(stringResource(R.string.home_menu_edit_home), onEditHome, position = ListItemPosition.Middle) {
            Icon(Iconax.Grid2, contentDescription = null)
        }
        HomeMenuItem(stringResource(R.string.home_resync_title), onReadMessagesAgain, position = ListItemPosition.Middle) {
            Icon(Iconax.RefreshCircle, contentDescription = null)
        }
        // Join Discord and Rate moved to Settings > Help, as upstream did.
        HomeMenuItem(
            label = stringResource(R.string.home_menu_show_banner),
            onClick = { onShowBannerImageChange(!showBannerImage) },
            position = ListItemPosition.Bottom,
            trailing = {
                Switch(checked = showBannerImage, onCheckedChange = null, colors = pennyWiseSwitchColors())
            },
        ) {
            Icon(Iconax.Gallery, contentDescription = null)
        }
        versionName?.let {
            Text(
                text = stringResource(R.string.home_version, it),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.sm),
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Cashiro's currency picker: a bottom sheet listing each currency the user
 * holds as a grouped row with a radio. Choosing one only changes which
 * currency Home displays; amounts are never converted or added here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeCurrencySheet(
    selected: String,
    currencies: List<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.md)
                .navigationBarsPadding(),
        ) {
            Text(
                text = stringResource(R.string.home_currency_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.md),
            )
            GroupedList {
                currencies.forEachIndexed { index, code ->
                    val name = remember(code) {
                        runCatching { java.util.Currency.getInstance(code).displayName }.getOrNull()
                    }
                    GroupedRow(
                        position = ListItemPosition.from(index, currencies.size),
                        onClick = { onSelect(code) },
                    ) {
                        Text(
                            text = if (name != null && name != code) "$name ($code)" else code,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        RadioButton(selected = code == selected, onClick = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeMenuItem(
    label: String,
    onClick: () -> Unit,
    position: ListItemPosition,
    trailing: (@Composable () -> Unit)? = null,
    icon: @Composable () -> Unit,
) {
    GroupedRow(position = position, onClick = onClick) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { icon() }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** One choice in the "Read messages again" dialog: a tappable title + what it does. */
@Composable
private fun ResyncOption(title: String, description: String, position: ListItemPosition, onClick: () -> Unit) {
    // The dialog is `surface`; grouped rows sit a step up, as cards do on a page.
    GroupedRow(position = position, onClick = onClick) {
        RowLabels(title = title, subtitle = description)
    }
}

/** Gap between the Sync and Add FABs in Home's floating stack. */
private val HomeFabStackGap = Spacing.smd

/** Share of the banner's height the list scrolls through while the banner fades out. */
private const val BANNER_FADE_FRACTION = 0.5f

/**
 * How far the FAB stack stands above the bottom edge: clear of the system bar and the
 * nav bar over it.
 */
internal fun homeFabStackBottomPadding(systemBarBottom: Dp): Dp = systemBarBottom + Dimensions.Component.fabBottomInset

/** Height of the FAB stack: the Add FAB, the gap and the Sync FAB above it. */
internal val HomeFabStackHeight = Dimensions.Component.fab + HomeFabStackGap + Dimensions.Component.iconButton

/**
 * Bottom content padding for Home's list: the whole floating FAB stack (its
 * inset above the nav bar, the Add FAB, the gap and the Sync FAB) plus a
 * breathing gap, so the last card can scroll fully clear of both FABs.
 * [systemBarBottom] is the Scaffold's bottom inset (the system nav bar).
 * Derived from the same tokens the stack is laid out with, so the two can't
 * drift apart again (the generic fabScrollClearance assumed a single FAB and
 * left the Goals card's figure under the Sync button).
 */
internal fun homeListBottomPadding(systemBarBottom: Dp): Dp =
    homeFabStackBottomPadding(systemBarBottom) + HomeFabStackHeight + Spacing.Layout.scrollBottomPadding
