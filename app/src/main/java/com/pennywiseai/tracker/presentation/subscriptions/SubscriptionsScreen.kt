package com.pennywiseai.tracker.presentation.subscriptions

import com.pennywiseai.tracker.ui.components.tonalTextFieldColors
import androidx.compose.material3.TextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import com.pennywiseai.tracker.ui.text.withCommittedText
import com.pennywiseai.tracker.ui.components.FormSheetButtons
import com.pennywiseai.tracker.ui.components.PennyWiseFormSheet
import com.pennywiseai.tracker.ui.components.orSupporting
import com.pennywiseai.tracker.ui.components.rememberAmountEntry
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.contacts.LocalMerchantDisplay
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.LoanEventEntity
import com.pennywiseai.tracker.data.database.entity.SubscriptionDirection
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.database.entity.formatAmount
import com.pennywiseai.tracker.domain.model.SubscriptionBillingCycle
import com.pennywiseai.tracker.domain.model.getAccountType
import com.pennywiseai.tracker.domain.spending.EmiSchedule
import com.pennywiseai.tracker.domain.spending.RecurringCharge
import com.pennywiseai.tracker.presentation.accounts.AccountMenuItem
import com.pennywiseai.tracker.presentation.accounts.AccountPickerField
import com.pennywiseai.tracker.presentation.accounts.icon
import com.pennywiseai.tracker.presentation.loans.LoanSheetTitle
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.animations.StaggeredEntrance
import com.pennywiseai.tracker.ui.animations.pwCollapse
import com.pennywiseai.tracker.ui.animations.pwExpand
import com.pennywiseai.tracker.ui.animations.rememberEntranceDone
import com.pennywiseai.tracker.ui.animations.staggerDelayMs
import com.pennywiseai.tracker.ui.components.*
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.ConnectedButtonPair
import com.pennywiseai.tracker.ui.components.IdentityAvatar
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.mascot.Mascot
import com.pennywiseai.tracker.ui.components.mascot.MascotShape
import com.pennywiseai.tracker.ui.components.pennyWiseFabContainerColor
import com.pennywiseai.tracker.ui.components.pennyWiseFabContentColor
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.components.skeleton.TransactionItemSkeleton
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.BrandIcons
import com.pennywiseai.tracker.ui.icons.CategoryIcons
import com.pennywiseai.tracker.ui.icons.CategoryMapping
import com.pennywiseai.tracker.ui.icons.categoryColor
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Balance
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.CloseCircle
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.EyeSlash
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Messages
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.icons.iconax.VideoPlay
import com.pennywiseai.tracker.ui.theme.*
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.income
import com.pennywiseai.tracker.ui.theme.spending
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The semantic state of a subscription's persisted next-payment date.
 *
 * This deliberately does not mutate or roll the date forward. Advancing the
 * schedule belongs to the domain use case; the screen only presents the date
 * that was persisted by the domain layer.
 */
internal enum class SubscriptionDueStatusKind {
    NO_DATE,
    OVERDUE,
    DUE_TODAY,
    DUE_TOMORROW,
    DUE_IN_DAYS,
    LATER,
    PAID,
}

/** Fill alpha for a swipeable glass row, so the swipe colour behind can't tint through. */
private const val SWIPE_ROW_FILL_ALPHA = 1f

internal data class SubscriptionDueStatus(
    val kind: SubscriptionDueStatusKind,
    val date: LocalDate? = null,
    val daysUntilDue: Long? = null,
)

internal fun subscriptionDueStatus(
    nextPaymentDate: LocalDate?,
    today: LocalDate,
    isPaidThisCycle: Boolean,
): SubscriptionDueStatus {
    if (nextPaymentDate == null) {
        return SubscriptionDueStatus(SubscriptionDueStatusKind.NO_DATE)
    }

    val daysUntilDue = ChronoUnit.DAYS.between(today, nextPaymentDate)
    return when {
        nextPaymentDate.isBefore(today) && !isPaidThisCycle ->
            SubscriptionDueStatus(
                kind = SubscriptionDueStatusKind.OVERDUE,
                date = nextPaymentDate,
                daysUntilDue = daysUntilDue,
            )
        nextPaymentDate.isBefore(today) && isPaidThisCycle ->
            SubscriptionDueStatus(
                kind = SubscriptionDueStatusKind.PAID,
                date = nextPaymentDate,
                daysUntilDue = daysUntilDue,
            )
        daysUntilDue == 0L ->
            SubscriptionDueStatus(
                kind = SubscriptionDueStatusKind.DUE_TODAY,
                date = nextPaymentDate,
                daysUntilDue = daysUntilDue,
            )
        daysUntilDue == 1L ->
            SubscriptionDueStatus(
                kind = SubscriptionDueStatusKind.DUE_TOMORROW,
                date = nextPaymentDate,
                daysUntilDue = daysUntilDue,
            )
        daysUntilDue in 2L..7L ->
            SubscriptionDueStatus(
                kind = SubscriptionDueStatusKind.DUE_IN_DAYS,
                date = nextPaymentDate,
                daysUntilDue = daysUntilDue,
            )
        else ->
            SubscriptionDueStatus(
                kind = SubscriptionDueStatusKind.LATER,
                date = nextPaymentDate,
                daysUntilDue = daysUntilDue,
            )
    }
}

private fun formatSubscriptionDate(date: LocalDate): String =
    date.format(AppDates.dateFormatter())

/**
 * The short date shown on a row ("Mar 27"). A date in another year keeps its
 * year so it cannot be mistaken for this one. The month/day order follows the
 * user's locale; if the platform cannot supply a pattern the format falls back
 * to the full localised date.
 */
private fun formatCompactSubscriptionDate(date: LocalDate, today: LocalDate): String {
    if (date.year != today.year) return formatSubscriptionDate(date)
    return date.format(AppDates.dayMonthFormatter())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    viewModel: SubscriptionsViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    onAddSubscriptionClick: () -> Unit = {},
    // A tab root has no back arrow; opened over another screen (an insight's or a calendar bill's link), it needs one.
    showBack: Boolean = false,
    /** Set when this is Plan's Bills section: Plan's title and switch. */
    planHost: com.pennywiseai.tracker.presentation.plan.PlanHost? = null,
    /** The bill a Home row was tapped on: scrolled to and tinted for a moment, once. */
    focusBillId: Long? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val loanEvents by viewModel.loanEvents.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // Subscription currently being marked-as-paid. Null = sheet closed.
    var markPaidTarget by remember { mutableStateOf<SubscriptionEntity?>(null) }
    // Suggested-payment candidates resolved when target changes. Empty list
    // = no recent SMS-derived matches (user falls through to date picker).
    var markPaidCandidates by remember {
        mutableStateOf<List<com.pennywiseai.tracker.data.database.entity.TransactionEntity>>(emptyList())
    }
    // Suggested bill under review. Null = sheet closed.
    var reviewTarget by remember { mutableStateOf<com.pennywiseai.tracker.domain.spending.RecurringSuggestion?>(null) }
    LaunchedEffect(markPaidTarget) {
        val target = markPaidTarget
        markPaidCandidates = if (target != null) viewModel.candidatesFor(target) else emptyList()
    }

    // Scroll behaviors for collapsible TopAppBar
    val hazeState = remember { HazeState() }
    val lazyListState = rememberLazyListState()
    val fabVisible by rememberFabStackVisible(lazyListState, overRows = false)

    // Staggered entrance — only animates on first composition
    val hasAnimated = rememberEntranceDone()

    // Opened on one bill (a Home row): scroll to it and tint it for a moment, once the bills
    // are in (upstream #1500). Saveable, so a rotation or a refreshed list doesn't do it again.
    // Its row is the bill's detail (tap marks paid, the menu edits), so no sheet opens.
    var focusPending by rememberSaveable { mutableStateOf(focusBillId != null) }
    var highlightId by remember { mutableStateOf<Long?>(null) }
    // Its row as the list stands now: suggestions can still arrive above it once the bills
    // are in, so the index follows them.
    val focusIndex by rememberUpdatedState(
        if (!focusPending || focusBillId == null) null
        else billIndex(
            billId = focusBillId,
            hasPlanSwitch = planHost != null,
            hasSuggestions = uiState.suggestions.isNotEmpty(),
            bills = uiState.activeSubscriptions,
        )
    )
    LaunchedEffect(uiState.isLoading) {
        if (!focusPending || uiState.isLoading) return@LaunchedEffect
        // An ended, hidden or deleted bill isn't listed: just the list.
        if (focusIndex == null) {
            focusPending = false
            return@LaunchedEffect
        }
        // Wait for the row at its index to be this bill. Bounded, so a list that never
        // settles still gets the scroll.
        val settled = withTimeoutOrNull(FOCUS_SETTLE_MILLIS) {
            snapshotFlow { focusIndex to lazyListState.layoutInfo }.first { (index, info) ->
                index != null && info.totalItemsCount > index &&
                    info.visibleItemsInfo.none { it.index == index && it.key != focusBillId }
            }
        }
        val index = settled?.first ?: focusIndex
        val info = lazyListState.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.key == focusBillId }
        if (index != null &&
            (row == null || row.offset < 0 || row.offset + row.size > info.viewportEndOffset - info.afterContentPadding)
        ) {
            lazyListState.scrollToItem(index)
        }
        // Spent only once it's on screen, so a rotation midway still lands on it.
        focusPending = false
        highlightId = focusBillId
    }
    LaunchedEffect(highlightId) {
        if (highlightId == null) return@LaunchedEffect
        if (ValueAnimator.areAnimatorsEnabled()) delay(FOCUS_HIGHLIGHT_MILLIS)
        highlightId = null
    }

    val context = LocalContext.current
    val undoLabel = stringResource(R.string.subscriptions_undo)
    val markPaidText = uiState.markPaidMessage?.asString()

    // Show snackbar when subscription is hidden
    LaunchedEffect(uiState.lastHiddenSubscription) {
        uiState.lastHiddenSubscription?.let { subscription ->
            val result = snackbarHostState.showSnackbar(
                message = context.getString(R.string.subscriptions_snackbar_hidden, subscription.merchantName),
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoHide()
            }
        }
    }

    // Mark-as-paid feedback snackbar (#412). The sheet itself closes
    // optimistically; the VM publishes the outcome string here.
    LaunchedEffect(uiState.markPaidMessage) {
        markPaidText?.let { msg ->
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
            viewModel.clearMarkPaidMessage()
        }
    }

    // "Payment settled": the user's own mark-paid / link gets the row's check + haptic.
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(uiState.settledSubscriptionId) {
        val id = uiState.settledSubscriptionId ?: return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        try { if (ValueAnimator.areAnimatorsEnabled()) delay(SETTLED_HOLD_MILLIS) } finally { viewModel.clearSettled(id) }
    }

    // "Not recurring" on a suggestion, undoable.
    LaunchedEffect(uiState.lastDismissedSuggestion) {
        uiState.lastDismissedSuggestion?.let { suggestion ->
            val result = snackbarHostState.showSnackbar(
                message = context.getString(R.string.subscriptions_suggestion_dismissed, suggestion.merchantName),
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoDismissSuggestion()
            } else {
                viewModel.clearDismissedSuggestion()
            }
        }
    }

    // Show snackbar with undo action when a subscription is ended.
    // ENDED is intentionally a "soft action" — there's the Cancelled section
    // for later recovery — but mirroring the hide-undo flow keeps parity
    // with the rest of the screen and gives an instant escape hatch.
    LaunchedEffect(uiState.lastEndedSubscription) {
        uiState.lastEndedSubscription?.let { subscription ->
            val result = snackbarHostState.showSnackbar(
                message = context.getString(R.string.subscriptions_snackbar_ended, subscription.merchantName),
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoEnd()
            }
        }
    }

    PennyWiseScaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        title = stringResource(if (planHost != null) R.string.nav_plan else R.string.subscriptions_title),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.subscriptions_back),
        hazeState = hazeState,
        floatingActionButton = {
            // A square "+" like Cashiro's, in the same container tone as the
            // other primary actions; shown only at the end of the list so it
            // never rests on a row's amount.
            AnimatedVisibility(
                visible = fabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                FloatingActionButton(
                    onClick = onAddSubscriptionClick,
                    containerColor = pennyWiseFabContainerColor,
                    contentColor = pennyWiseFabContentColor
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.subscriptions_add)
                    )
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.content,
                end = Dimensions.Padding.content,
                top = Dimensions.Padding.content + paddingValues.calculateTopPadding(),
                // Leaves room to scroll the last row clear of the FAB.
                bottom = paddingValues.calculateBottomPadding() +
                    Dimensions.Component.fabStackScrollClearance
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            flingBehavior = rememberOverscrollFlingBehavior { lazyListState }
        ) {
            if (planHost != null) {
                item(key = "plan_switch") { com.pennywiseai.tracker.presentation.plan.PlanSwitcher(planHost) }
            }

            // Total Monthly Subscriptions Summary (0ms delay)
            item {
                StaggeredEntrance(delayMs = 0L, skip = hasAnimated) {
                    // Expense subscriptions only, per currency (or in the display
                    // currency in unified mode): never one figure across currencies.
                    val expenseTotals = remember(
                        uiState.activeSubscriptions,
                        uiState.isUnifiedMode,
                        uiState.displayCurrency,
                        uiState.convertedAmounts
                    ) {
                        expenseSubscriptionTotals(
                            subscriptions = uiState.activeSubscriptions,
                            isUnified = uiState.isUnifiedMode,
                            displayCurrency = uiState.displayCurrency,
                            convertedAmounts = uiState.convertedAmounts
                        )
                    }
                    // Income plans are totalled on their own, never into the cost.
                    val incomeTotals = remember(
                        uiState.activeSubscriptions,
                        uiState.isUnifiedMode,
                        uiState.displayCurrency,
                        uiState.convertedAmounts
                    ) {
                        incomeSubscriptionTotals(
                            subscriptions = uiState.activeSubscriptions,
                            isUnified = uiState.isUnifiedMode,
                            displayCurrency = uiState.displayCurrency,
                            convertedAmounts = uiState.convertedAmounts
                        )
                    }
                    TotalSubscriptionsSummary(
                        totals = expenseTotals,
                        incomeTotals = incomeTotals,
                        // The same count as Home's card: bills, not income plans.
                        activeCount = uiState.activeSubscriptions.count { it.direction == SubscriptionDirection.EXPENSE },
                        paidThisCycleCount = uiState.paidThisCycleCount,
                        fallbackCurrency = uiState.displayCurrency ?: "INR"
                    )
                }
            }

            // Suggested: repeating payments found in history, not tracked yet.
            // Above the active list so they're seen; they never touch the totals.
            if (uiState.suggestions.isNotEmpty()) {
                item(key = "suggested-header") {
                    SectionHeaderV2(
                        title = stringResource(R.string.subscriptions_suggested_section),
                        subtitle = stringResource(R.string.subscriptions_suggested_hint)
                    )
                }
                item(key = "suggested-list") {
                    var showAll by rememberSaveable { mutableStateOf(false) }
                    val shown = if (showAll) uiState.suggestions else uiState.suggestions.take(SUGGESTIONS_PREVIEW)
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        shown.forEach { suggestion ->
                            androidx.compose.runtime.key(suggestion.key) {
                                SuggestedSubscriptionItem(
                                    suggestion = suggestion,
                                    onReview = { reviewTarget = suggestion },
                                    onDismiss = { viewModel.dismissSuggestion(suggestion) }
                                )
                            }
                        }
                        if (uiState.suggestions.size > SUGGESTIONS_PREVIEW) {
                            TextButton(
                                onClick = { showAll = !showAll },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                                shapes = ButtonDefaults.shapes()
                            ) {
                                Text(
                                    if (showAll) stringResource(R.string.subscriptions_suggested_show_less)
                                    else stringResource(R.string.subscriptions_suggested_show_all, uiState.suggestions.size)
                                )
                            }
                        }
                    }
                }
            }

            // Active Subscriptions (staggered 50ms per item, starting at 50ms). Income
            // plans (an allowance, rent received) get their own section: they are
            // not part of the cost above, so they shouldn't sit among the costs.
            val (incomePlans, costPlans) = uiState.activeSubscriptions
                .partition { it.direction == SubscriptionDirection.INCOME }
            listOf(
                costPlans to R.string.subscriptions_active_section,
                incomePlans to R.string.subscriptions_income_section,
            ).forEach { (plans, titleRes) ->
                if (plans.isEmpty()) return@forEach
                // Plans that read the same (name, cycle) get a line naming the account
                // or start date, so three "Salary · Monthly" rows can be told apart (#307).
                val lookAlikes = lookAlikeSubscriptionIds(plans)
                item(key = "section-$titleRes") {
                    SectionHeaderV2(title = stringResource(titleRes))
                }
                itemsIndexed(
                    items = plans,
                    key = { _, item -> item.id }
                ) { index, subscription ->
                    StaggeredEntrance(delayMs = staggerDelayMs(index), skip = hasAnimated, modifier = Modifier.animateItem()) {
                        SwipeableSubscriptionItem(
                            subscription = subscription,
                            accounts = accounts,
                            showIdentityLine = subscription.id in lookAlikes,
                            isPaidThisCycle = subscription.id in uiState.paidThisCycleIds,
                            settled = subscription.id == uiState.settledSubscriptionId,
                            highlighted = subscription.id == highlightId,
                            convertedAmount = uiState.convertedAmounts[subscription.id],
                            displayCurrency = uiState.displayCurrency,
                            onTap = { markPaidTarget = subscription },
                            onHide = { viewModel.hideSubscription(subscription.id) },
                            onMarkAsEnded = { viewModel.markAsEnded(subscription.id) },
                            onEdit = { merchantName, amount, nextDate, category, billingCycle, account, accountChanged, totalPayments, paymentsMade, loanPrincipal, interestRate ->
                                viewModel.updateSubscription(subscription.id, merchantName, amount, nextDate, category, billingCycle, account, accountChanged, totalPayments, paymentsMade, loanPrincipal, interestRate)
                            },
                            onDelete = { viewModel.deleteSubscription(subscription.id) },
                            loanEvents = loanEvents[subscription.id].orEmpty(),
                            onAddLoanEvent = viewModel::addLoanEvent,
                            onRemoveLoanEvent = viewModel::removeLoanEvent,
                        )
                    }
                }
            }

            // Cancelled subscriptions (collapsible; only rendered when any
            // exist so the section disappears entirely on empty state).
            // Stable key so `rememberSaveable` below isn't bound to the
            // positional slot index — without it, expanding the section and
            // then reactivating / hiding an active subscription would shift
            // the index and silently collapse the section.
            if (uiState.endedSubscriptions.isNotEmpty()) {
                item(key = "cancelled-section") {
                    var expanded by rememberSaveable { mutableStateOf(false) }
                    EndedSubscriptionsSection(
                        endedSubscriptions = uiState.endedSubscriptions,
                        expanded = expanded,
                        onToggle = { expanded = !expanded },
                        onReactivate = { viewModel.reactivateSubscription(it) },
                        onDelete = { viewModel.deleteSubscription(it) }
                    )
                }
            }

            // Empty State — only when there's truly nothing to show. A user
            // who has ended every subscription would otherwise see the
            // "No subscriptions detected yet" message right above their
            // Cancelled section, which is contradictory.
            if (uiState.activeSubscriptions.isEmpty() &&
                uiState.endedSubscriptions.isEmpty() &&
                uiState.suggestions.isEmpty() &&
                !uiState.isLoading
            ) {
                item {
                    PennyWiseEmptyState(
                        icon = Iconax.VideoPlay,
                        headline = stringResource(R.string.subscriptions_empty_headline),
                        description = stringResource(R.string.subscriptions_empty_description),
                        mascot = { Mascot(size = Dimensions.Icon.extraLarge, shape = MascotShape.Bell, interactive = true) }
                    )
                }
            }

            // Loading State
            if (uiState.isLoading) {
                items(5) {
                    SubscriptionItemSkeleton()
                }
            }
        }
    }

    reviewTarget?.let { target ->
        RecurringSuggestionSheet(
            suggestion = target,
            onDismiss = { reviewTarget = null },
            onTrack = { amount -> viewModel.acceptSuggestion(target, amount) },
            onNotRecurring = { viewModel.dismissSuggestion(target) }
        )
    }

    // Mark-as-paid sheet (#412). Rendered at screen scope so a list item
    // re-composition (snackbar, scroll) can't tear down the sheet.
    markPaidTarget?.let { target ->
        MarkAsPaidSheet(
            subscription = target,
            loanEvents = loanEvents[target.id].orEmpty(),
            isPaidThisCycle = target.id in uiState.paidThisCycleIds,
            candidates = markPaidCandidates,
            onDismiss = { markPaidTarget = null },
            onConfirm = { paymentDate ->
                viewModel.markAsPaid(target.id, paymentDate)
            },
            onLinkExisting = { txn ->
                viewModel.linkExistingTransaction(target.id, txn.id)
            },
        )
    }
}

/** "3 of 12 paid · ₹4,500 left" for a plan with an end (#1061), null for one that keeps renewing. */
@Composable
internal fun paymentsProgress(subscription: SubscriptionEntity, loanEvents: List<LoanEventEntity> = emptyList()): String? {
    val total = subscription.totalPayments ?: return null
    val left = RecurringCharge.amountLeft(subscription) ?: return null
    val plan = remember(subscription, loanEvents) { EmiSchedule.of(subscription, loanEvents) }
    if (plan != null) {
        return stringResource(
            R.string.subscriptions_payments_progress_emi,
            subscription.paymentsMade,
            total,
            // Principal only: what's left to pay is on the schedule sheet, whose
            // last instalment absorbs the rounding (count × EMI can differ by paise).
            CurrencyFormatter.formatCurrency(plan.outstandingPrincipal, subscription.currency)
        )
    }
    return stringResource(
        R.string.subscriptions_payments_progress,
        subscription.paymentsMade,
        total,
        CurrencyFormatter.formatCurrency(left, subscription.currency)
    )
}

/** Suggestions shown before "Show all". */
private const val SUGGESTIONS_PREVIEW = 3

/** Category names that carry no glyph of their own: an unknown merchant falls back to initials. */
private val GENERIC_CATEGORIES = setOf("others", "other", "uncategorized")

/** Categories that name the whole list, not the plan: the plan's own name picks a better glyph. */
private val BUCKET_CATEGORIES = GENERIC_CATEGORIES + "subscriptions"

/**
 * Built-ins only income lands in: a plan's name never names one. "Freelance" shares the
 * laptop with "cloud", "software" and "internet", which would draw a storage plan as Freelance.
 */
private val INCOME_ONLY_CATEGORIES = setOf("salary", "income", "freelance")

/**
 * A subscription's avatar: the brand logo or its category's illustration when
 * either is known, else the merchant's identity initials, never the generic
 * "Others" shapes glyph that made every unknown plan look the same.
 */
@Composable
internal fun SubscriptionAvatar(
    merchantName: String,
    category: String?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val effective = remember(merchantName, category) {
        category?.takeIf { it.isNotBlank() } ?: CategoryMapping.getCategory(merchantName)
    }
    // "Subscriptions" only says what the screen already says: when the plan's own
    // name names a built-in category ("... insurance"), draw that one's glyph rather
    // than the TV every plan in the bucket shares.
    val glyphCategory = remember(merchantName, effective) {
        if (effective.lowercase() in BUCKET_CATEGORIES) {
            CategoryIcons.keywordKeyFor(merchantName)?.let { key ->
                CategoryIcons.builtinKeys.entries.firstOrNull { it.value == key }?.key
            }?.takeIf { it.lowercase() !in BUCKET_CATEGORIES && it.lowercase() !in INCOME_ONLY_CATEGORIES } ?: category
        } else {
            category
        }
    }
    val hasGlyph = remember(merchantName, effective, glyphCategory) {
        BrandIcons.getIconResource(merchantName) != null ||
            effective.lowercase() !in GENERIC_CATEGORIES ||
            glyphCategory != category
    }
    if (hasGlyph) {
        BrandIcon(merchantName = merchantName, category = glyphCategory, modifier = modifier, size = size)
    } else {
        IdentityAvatar(name = merchantName, modifier = modifier, size = size)
    }
}

@Composable
private fun EndedSubscriptionsSection(
    endedSubscriptions: List<SubscriptionEntity>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onReactivate: (Long) -> Unit,
    onDelete: (Long) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.subscriptions_cancelled_section, endedSubscriptions.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = stringResource(if (expanded) R.string.subscriptions_collapse else R.string.subscriptions_expand),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(visible = expanded, enter = pwExpand(), exit = pwCollapse()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                endedSubscriptions.forEach { sub ->
                    EndedSubscriptionItem(
                        subscription = sub,
                        onReactivate = { onReactivate(sub.id) },
                        onDelete = { onDelete(sub.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EndedSubscriptionItem(
    subscription: SubscriptionEntity,
    onReactivate: () -> Unit,
    onDelete: () -> Unit
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subscription.merchantName.withoutLeadingSymbols(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = CurrencyFormatter.formatCurrency(
                        subscription.amount, subscription.currency
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                subscription.totalPayments?.let { total ->
                    Text(
                        text = stringResource(R.string.subscriptions_payments_count, subscription.paymentsMade, total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TextButton(onClick = onReactivate, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.subscriptions_reactivate)) }
            IconButton(onClick = { showDeleteConfirm = true }, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    imageVector = Iconax.Trash,
                    contentDescription = stringResource(R.string.subscriptions_action_delete),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (showDeleteConfirm) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.subscriptions_delete_title),
            message = stringResource(R.string.subscriptions_delete_permanently_message, subscription.merchantName),
            confirmLabel = stringResource(R.string.subscriptions_action_delete),
            onConfirm = {
                showDeleteConfirm = false
                onDelete()
            },
            dismissLabel = stringResource(R.string.subscriptions_action_cancel),
            onDismiss = { showDeleteConfirm = false },
            icon = Iconax.Trash,
            destructive = true,
        )
    }
}

/**
 * The header card: "Total Subscriptions" with how many are active (and how many
 * are already paid this cycle), a round glyph, and two tiles with the monthly
 * and yearly cost. [totals] carries one figure per currency, so a rupee and a
 * dollar subscription read "₹399 · $30" rather than being added together.
 */
@Composable
private fun TotalSubscriptionsSummary(
    totals: SubscriptionExpenseTotals,
    incomeTotals: SubscriptionExpenseTotals,
    activeCount: Int,
    paidThisCycleCount: Int,
    fallbackCurrency: String,
) {
    // Subtitle shape:
    //   no paid yet  → "5 active subscriptions"
    //   some paid    → "3 of 5 paid this cycle"
    //   all paid     → "All 5 paid this cycle ✓"
    val subtitle = when {
        activeCount == 0 -> stringResource(R.string.subscriptions_summary_none_active)
        paidThisCycleCount == 0 -> pluralStringResource(R.plurals.subscriptions_summary_active, activeCount, activeCount)
        paidThisCycleCount == activeCount -> pluralStringResource(R.plurals.subscriptions_summary_all_paid, activeCount, activeCount)
        else -> stringResource(R.string.subscriptions_summary_some_paid, paidThisCycleCount, activeCount)
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = Dimensions.Padding.card
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.subscriptions_total_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(Spacing.md))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            SubscriptionCostTile(
                label = stringResource(R.string.subscriptions_monthly_label),
                amount = CurrencyFormatter.formatByCurrency(
                    totals.monthly,
                    fallbackCurrency = fallbackCurrency
                ),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            SubscriptionCostTile(
                label = stringResource(R.string.subscriptions_yearly_label),
                amount = CurrencyFormatter.formatByCurrency(
                    totals.yearly,
                    fallbackCurrency = fallbackCurrency
                ),
                // Same fill as Monthly: a tinted tile read as the selected one of a pair.
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }

        // The tiles are the cost only. What income plans bring in gets its own
        // line, per currency, so the green "+" rows below don't look counted.
        val incomeMonthly = incomeTotals.monthly.filterValues { it.amount.signum() != 0 }
        if (incomeMonthly.isNotEmpty()) {
            Spacer(modifier = Modifier.height(Spacing.sm))
            Text(
                text = stringResource(
                    R.string.subscriptions_income_note,
                    CurrencyFormatter.formatByCurrency(incomeMonthly, signPrefix = "+", fallbackCurrency = fallbackCurrency)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.income
            )
        }
    }
}

/** One of the two cost tiles: a small tracked label over a centred figure. */
@Composable
private fun SubscriptionCostTile(
    label: String,
    amount: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(
                color = containerColor.copy(alpha = Dimensions.Alpha.surface),
                shape = MaterialTheme.shapes.large
            )
            .padding(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            // Sentence case, the same word the rows use (#307).
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(Spacing.sm))
        // A mixed-currency figure ("₹3,999 · $300") is long: it shrinks to fit
        // on one line rather than wrapping or being cut off.
        AmountText(
            text = amount,
            style = PennyWiseText.amountMedium,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * One metadata pill on a subscription row (Cashiro-style): a fully rounded
 * tonal chip with an optional leading icon. Single line, ellipsised, so a row
 * of pills never wraps.
 */
@Composable
private fun SubscriptionPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    emphasized: Boolean = false,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = CircleShape,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.small),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeableSubscriptionItem(
    subscription: SubscriptionEntity,
    accounts: List<AccountBalanceEntity> = emptyList(),
    isPaidThisCycle: Boolean = false,
    today: LocalDate = LocalDate.now(),
    convertedAmount: BigDecimal? = null,
    displayCurrency: String? = null,
    onTap: () -> Unit = {},
    onEditRequested: (() -> Unit)? = null,
    settled: Boolean = false,
    /** The bill the screen was opened on: a raised neutral tone for a moment. */
    highlighted: Boolean = false,
    onHide: () -> Unit,
    onMarkAsEnded: () -> Unit = {},
    onEdit: (merchantName: String, amount: BigDecimal, nextDate: LocalDate?, category: String?, billingCycle: String, account: AccountBalanceEntity?, accountChanged: Boolean, totalPayments: Int?, paymentsMade: Int, loanPrincipal: BigDecimal?, interestRate: BigDecimal?) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onDelete: () -> Unit = {},
    loanEvents: List<LoanEventEntity> = emptyList(),
    onAddLoanEvent: ((LoanEventEntity) -> Unit)? = null,
    onRemoveLoanEvent: ((LoanEventEntity) -> Unit)? = null,
    showIdentityLine: Boolean = false,
) {
    // Display-only alias for the stored merchant (e.g. a resolved contact for
    // a raw VPA); the stored name is never changed.
    val merchantDisplay = LocalMerchantDisplay.current
    var showSmsBody by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSchedule by remember { mutableStateOf(false) }
    var loanAction by remember { mutableStateOf<LoanEventAction?>(null) }
    val emiPlan = remember(subscription, loanEvents) { EmiSchedule.of(subscription, loanEvents) }
    val requestEdit = { onEditRequested?.invoke() ?: run { showEditDialog = true } }

    // Money out reads in the expense colour, money in (an allowance, a top-up)
    // in the income colour, with a "+" so a recurring income reads apart without colour.
    val isIncome = subscription.direction == SubscriptionDirection.INCOME
    val amountColor = if (isIncome) MaterialTheme.colorScheme.income else MaterialTheme.colorScheme.spending
    val amountPrefix = if (isIncome) "+" else ""

    // Not rememberSaveable: a restored row (e.g. after Undo) must start at rest, or onDismiss re-fires.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val dismissState = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    // M3 re-runs onDismiss whenever the lambda changes while dismissed, so keep it stable.
    val currentOnHide by rememberUpdatedState(onHide)
    val currentRequestEdit by rememberUpdatedState(requestEdit)
    val scope = rememberCoroutineScope()
    val onDismiss = remember {
        { value: SwipeToDismissBoxValue ->
            if (value == SwipeToDismissBoxValue.StartToEnd) {
                // Swipe right edits: the row stays, so put it back at rest.
                scope.launch { dismissState.reset() }
                currentRequestEdit()
            } else {
                currentOnHide()
            }
            Unit
        }
    }

    SwipeToDismissBox(
        modifier = Modifier.testTag("subscription_item_${subscription.id}"),
        state = dismissState,
        onDismiss = onDismiss,
        backgroundContent = {
            val color by animateColorAsState(
                when (dismissState.targetValue) {
                    SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primary
                    SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.error
                    else -> Color.Transparent
                },
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "background color"
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Rounded like the card, so no square colour shows behind it.
                    .background(color, MaterialTheme.shapes.extraLarge)
                    .padding(horizontal = Dimensions.Padding.content),
                contentAlignment = when (dismissState.targetValue) {
                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                    else -> Alignment.CenterEnd
                }
            ) {
                Icon(
                    imageVector = when (dismissState.targetValue) {
                        SwipeToDismissBoxValue.StartToEnd -> Iconax.Edit2
                        else -> Iconax.EyeSlash
                    },
                    contentDescription = stringResource(
                        if (dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd) {
                            R.string.subscription_swipe_edit
                        } else {
                            R.string.subscription_swipe_hide
                        }
                    ),
                    tint = when (dismissState.targetValue) {
                        SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.onPrimary
                        else -> MaterialTheme.colorScheme.onError
                    }
                )
            }
        },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                // A neutral raise, so every ink on the row still reads on it.
                val rowTint by animateColorAsState(
                    if (highlighted) MaterialTheme.colorScheme.surfaceContainerHighest
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
                    label = "focus highlight"
                )
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    tint = rowTint,
                    // Opaque glass: the swipe's edit/hide colour sits right
                    // behind this card and must not tint through it.
                    solidFillAlpha = SWIPE_ROW_FILL_ALPHA,
                    // Tap = mark as paid (#412). Existing SMS-body expand
                    // moved to the kebab menu's "View source" item so the
                    // primary tap action is meaningful for ALL subs, not
                    // only those that arrived via SMS.
                    onClick = onTap,
                    contentPadding = Dimensions.Padding.none
                ) {
                    val progressLine = paymentsProgress(subscription, loanEvents)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = Dimensions.Padding.content,
                                end = Dimensions.Padding.content,
                                top = Dimensions.Padding.content,
                                // The progress line below takes the bottom edge.
                                bottom = if (progressLine != null) Spacing.xs else Dimensions.Padding.content,
                            ),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Brand Icon
                        SettledCheck(settled = settled, size = Dimensions.Icon.avatarLarge) {
                            SubscriptionAvatar(
                                merchantName = subscription.merchantName,
                                category = subscription.category,
                                size = Dimensions.Icon.avatarLarge,
                            )
                        }

                        // Content
                        // No extra end padding: the row's spacing already parts it from the
                        // amount, and the name needs every dp it can get.
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            // First line: the name takes every dp the amount leaves, on
                            // one line with an ellipsis (72). The amount column used to sit
                            // beside the whole block and pinch the name into two lines.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    // A leading emoji ("🏠 Home loan") is already the avatar's
                                    // job; in the text it only pushed the name over.
                                    text = (merchantDisplay(subscription.merchantName) ?: subscription.merchantName)
                                        .withoutLeadingSymbols(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                // Capped, so a long figure shrinks to fit instead of
                                // squeezing the name.
                                AmountText(
                                    text = if (convertedAmount != null && displayCurrency != null) {
                                        CurrencyFormatter.signed(amountPrefix, CurrencyFormatter.formatCurrency(convertedAmount, displayCurrency))
                                    } else {
                                        CurrencyFormatter.signed(amountPrefix, subscription.formatAmount())
                                    },
                                    style = PennyWiseText.amountRow,
                                    fontWeight = FontWeight.SemiBold,
                                    color = amountColor,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.widthIn(max = Dimensions.Component.rowAmountMaxWidth),
                                )
                            }

                            // Metadata: ONE line of pills, like Cashiro's -
                            // [calendar] date or status, paid state, billing
                            // cycle, category. Overdue reads in the error
                            // role, due within three days in the warning role.
                            // The cycle / category pills give way (ellipsis)
                            // first so the date never wraps onto a second line.
                            Spacer(modifier = Modifier.height(Spacing.xs))
                            val dueStatus = subscriptionDueStatus(
                                nextPaymentDate = subscription.nextPaymentDate,
                                today = today,
                                isPaidThisCycle = isPaidThisCycle,
                            )
                            val dueSoon = dueStatus.kind in setOf(
                                SubscriptionDueStatusKind.DUE_TODAY,
                                SubscriptionDueStatusKind.DUE_TOMORROW,
                                SubscriptionDueStatusKind.DUE_IN_DAYS,
                            ) && dueStatus.daysUntilDue != null && dueStatus.daysUntilDue <= 3L
                            val isOverdue = dueStatus.kind == SubscriptionDueStatusKind.OVERDUE
                            val dateContainer = when {
                                isOverdue -> MaterialTheme.colorScheme.errorContainer
                                dueSoon -> MaterialTheme.colorScheme.warning.copy(
                                    alpha = Dimensions.Alpha.tonalIconContainer
                                )
                                else -> MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                            val dateContent = when {
                                isOverdue -> MaterialTheme.colorScheme.onErrorContainer
                                dueSoon -> MaterialTheme.colorScheme.warning
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            // Second line: one line of whole pills (any that don't fit
                            // are left out rather than squeezed to an unreadable "M…"),
                            // then the amount in the plan's own currency when converted.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FlowRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    itemVerticalAlignment = Alignment.CenterVertically,
                                    maxLines = 1,
                                ) {
                                    SubscriptionPill(
                                        text = when (dueStatus.kind) {
                                            SubscriptionDueStatusKind.OVERDUE ->
                                                stringResource(R.string.subscription_overdue)
                                            SubscriptionDueStatusKind.DUE_TODAY ->
                                                stringResource(R.string.subscriptions_due_today)
                                            SubscriptionDueStatusKind.DUE_TOMORROW ->
                                                stringResource(R.string.subscriptions_due_tomorrow)
                                            SubscriptionDueStatusKind.DUE_IN_DAYS ->
                                                pluralStringResource(
                                                    R.plurals.subscriptions_due_in_days,
                                                    (dueStatus.daysUntilDue ?: 0L).toInt(),
                                                    dueStatus.daysUntilDue ?: 0L,
                                                )
                                            SubscriptionDueStatusKind.PAID,
                                            SubscriptionDueStatusKind.LATER ->
                                                dueStatus.date
                                                    ?.let { formatCompactSubscriptionDate(it, today) }
                                                    .orEmpty()
                                            SubscriptionDueStatusKind.NO_DATE ->
                                                stringResource(R.string.subscriptions_no_date)
                                        },
                                        containerColor = dateContainer,
                                        contentColor = dateContent,
                                        icon = Iconax.Calendar.takeIf {
                                            dueStatus.kind != SubscriptionDueStatusKind.NO_DATE
                                        },
                                        emphasized = isOverdue || dueSoon,
                                    )
                                    // Paid this cycle (#412) - computed in the VM
                                    // (today-anchored cycle check, shared with the
                                    // partition sort).
                                    if (isPaidThisCycle) {
                                        SubscriptionPill(
                                            text = subscription.lastPaidAt?.let {
                                                stringResource(
                                                    R.string.subscriptions_paid_on,
                                                    formatCompactSubscriptionDate(it, today),
                                                )
                                            } ?: stringResource(R.string.subscription_paid),
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            icon = Icons.Rounded.CheckCircle,
                                        )
                                    }
                                    SubscriptionPill(
                                        text = subscriptionBillingCycleLabel(subscription.billingCycle),
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    subscription.category?.takeIf { it.isNotBlank() }?.let { category ->
                                        // The category's own colour, as everywhere else it is named.
                                        val tone = categoryColor(category)
                                        SubscriptionPill(
                                            text = categoryLabel(category),
                                            containerColor = tone.copy(alpha = Dimensions.Alpha.tonalIconContainer),
                                            contentColor = tone,
                                        )
                                    }
                                    if (!subscription.smsBody.isNullOrBlank()) {
                                        Icon(
                                            imageVector = Iconax.Messages,
                                            contentDescription = stringResource(R.string.subscriptions_sms_available),
                                            modifier = Modifier
                                                .padding(vertical = Spacing.xs)
                                                .size(Dimensions.Icon.small),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                if (convertedAmount != null && displayCurrency != null) {
                                    AmountText(
                                        text = "(${subscription.formatAmount()})",
                                        style = PennyWiseText.amountSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.widthIn(max = Dimensions.Component.rowAmountMaxWidth),
                                    )
                                }
                            }
                            if (showIdentityLine) {
                                Text(
                                    text = subscriptionIdentityLine(subscription),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = Spacing.xs),
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showMenu = true },
                                modifier = Modifier.size(Dimensions.Component.minTouchTarget),
                                shapes = IconButtonDefaults.shapes()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.subscriptions_more_options),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            PennyWiseDropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                AccountMenuItem(
                                    // Income isn't paid, it comes in: the sheet it opens says "received" too.
                                    text = stringResource(
                                        if (isIncome) R.string.subscriptions_menu_mark_received else R.string.subscriptions_menu_mark_paid
                                    ),
                                    icon = Icons.Rounded.CheckCircle,
                                    onClick = {
                                        showMenu = false
                                        onTap()
                                    }
                                )
                                if (emiPlan != null) {
                                    AccountMenuItem(
                                        text = stringResource(R.string.subscriptions_menu_emi_schedule),
                                        icon = Iconax.Calendar,
                                        onClick = {
                                            showMenu = false
                                            showSchedule = true
                                        }
                                    )
                                }
                                if (!subscription.smsBody.isNullOrBlank()) {
                                    AccountMenuItem(
                                        text = stringResource(R.string.subscriptions_menu_view_source),
                                        icon = Iconax.Messages,
                                        onClick = {
                                            showMenu = false
                                            showSmsBody = !showSmsBody
                                        }
                                    )
                                }
                                AccountMenuItem(
                                    text = stringResource(R.string.subscriptions_menu_edit),
                                    icon = Iconax.Edit2,
                                    onClick = {
                                        showMenu = false
                                        requestEdit()
                                    }
                                )
                                AccountMenuItem(
                                    text = stringResource(R.string.subscriptions_menu_end),
                                    icon = Iconax.CloseCircle,
                                    onClick = {
                                        showMenu = false
                                        onMarkAsEnded()
                                    }
                                )
                                AccountMenuItem(
                                    text = stringResource(R.string.subscriptions_action_delete),
                                    icon = Iconax.Trash,
                                    onClick = {
                                        showMenu = false
                                        showDeleteConfirm = true
                                    },
                                    destructive = true
                                )
                            }
                        }
                    }
                    // Its own line under the whole row, from the name's edge to the
                    // card's: inside the name column it wrapped and cut its figure
                    // ("... prin..") beside the amount and menu.
                    progressLine?.let { progress ->
                        // One line, shrinking to fit: it carries an amount,
                        // which is never cut off, and the row stays at most
                        // name + pills + this line. On an EMI plan the line is
                        // the visible way into the schedule (the row tap marks
                        // it paid), so it reads as a link.
                        val scheduleLabel = stringResource(R.string.subscriptions_menu_emi_schedule)
                        val lineColor = if (emiPlan != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = Dimensions.Padding.content + Dimensions.Icon.avatarLarge + Spacing.md,
                                    end = Dimensions.Padding.content,
                                    bottom = Dimensions.Padding.content,
                                )
                                .then(
                                    if (emiPlan != null) {
                                        Modifier
                                            .clip(CircleShape)
                                            .clickable(onClickLabel = scheduleLabel, role = Role.Button) {
                                                showSchedule = true
                                            }
                                    } else {
                                        Modifier
                                    }
                                ),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            // Top: on a wrapped line the icon stays beside the first line.
                            verticalAlignment = Alignment.Top,
                        ) {
                            // Every progress line carries the icon, so plan rows match.
                            Icon(
                                imageVector = Iconax.Calendar,
                                contentDescription = null,
                                modifier = Modifier.size(Dimensions.Icon.small),
                                tint = lineColor,
                            )
                            // Wraps rather than clipping: "18 of 240 paid · ₹29,3…" hid
                            // the figure the line is there to show.
                            Text(
                                text = progress,
                                style = MaterialTheme.typography.bodySmall,
                                color = lineColor,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // SMS Body Display (expandable)
                if (showSmsBody && !subscription.smsBody.isNullOrBlank()) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        tint = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentPadding = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(Dimensions.Padding.content)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Iconax.Messages,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(Dimensions.Icon.medium)
                                )
                                Spacer(modifier = Modifier.width(Spacing.sm))
                                Text(
                                    text = stringResource(
                                        if (subscription.bankName == "Manual Entry") R.string.subscriptions_source_notes
                                        else R.string.subscriptions_source_original_sms
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(Spacing.sm))

                            // SMS text in monospace font
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = CurrencyFormatter.maskAmountsIn(subscription.smsBody),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    modifier = Modifier.padding(Spacing.md)
                                )
                            }
                        }
                    }
                }
            }
        }
    )

    if (showSchedule && emiPlan != null) {
        EmiScheduleSheet(
            subscription = subscription,
            plan = emiPlan,
            onDismiss = { showSchedule = false },
            onAction = onAddLoanEvent?.let { { action: LoanEventAction -> loanAction = action } },
            onUndo = onRemoveLoanEvent,
        )
    }

    val action = loanAction
    if (action != null && emiPlan != null && onAddLoanEvent != null) {
        LoanEventSheet(
            subscription = subscription,
            plan = emiPlan,
            events = loanEvents,
            action = action,
            onDismiss = { loanAction = null },
            onSave = onAddLoanEvent,
        )
    }

    if (showEditDialog) {
        EditSubscriptionDialog(
            subscription = subscription,
            accounts = accounts,
            onDismiss = { showEditDialog = false },
            onSave = { merchantName, amount, nextDate, category, billingCycle, account, accountChanged, totalPayments, paymentsMade, loanPrincipal, interestRate ->
                onEdit(merchantName, amount, nextDate, category, billingCycle, account, accountChanged, totalPayments, paymentsMade, loanPrincipal, interestRate)
                showEditDialog = false
            }
        )
    }

    if (showDeleteConfirm) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.subscriptions_delete_title),
            message = stringResource(R.string.subscriptions_delete_message, subscription.merchantName),
            confirmLabel = stringResource(R.string.subscriptions_action_delete),
            onConfirm = {
                onDelete()
                showDeleteConfirm = false
            },
            dismissLabel = stringResource(R.string.subscriptions_action_cancel),
            onDismiss = { showDeleteConfirm = false },
            icon = Iconax.Trash,
            destructive = true,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditSubscriptionDialog(
    subscription: SubscriptionEntity,
    accounts: List<AccountBalanceEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (merchantName: String, amount: BigDecimal, nextDate: LocalDate?, category: String?, billingCycle: String, account: AccountBalanceEntity?, accountChanged: Boolean, totalPayments: Int?, paymentsMade: Int, loanPrincipal: BigDecimal?, interestRate: BigDecimal?) -> Unit
) {
    var merchantName by remember { mutableStateOf(subscription.merchantName) }
    var amountText by remember { mutableStateOf(subscription.amount.toPlainString()) }
    var category by remember { mutableStateOf(subscription.category.orEmpty()) }
    var billingCycle by remember(subscription.id) { mutableStateOf(subscription.billingCycle) }
    val parsedCycle = remember(billingCycle) { SubscriptionBillingCycle.parse(billingCycle) }
    var customCycleCount by remember(subscription.id) {
        mutableStateOf(parsedCycle.count.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt())
    }
    var customCycleCountInput by remember(subscription.id) { mutableStateOf(parsedCycle.count.toString()) }
    var customCycleUnit by remember(subscription.id) { mutableStateOf(parsedCycle.unit) }
    var showBillingCycleMenu by remember { mutableStateOf(false) }
    var nextDate by remember { mutableStateOf(subscription.nextPaymentDate) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    // Whether the user actually changed the account. Guards against wiping a
    // stored account the picker can't represent (e.g. one not yet in the
    // balance list) when the user edits other fields and saves.
    var accountChanged by remember(subscription.id) { mutableStateOf(false) }
    var selectedAccount by remember(subscription.id) {
        mutableStateOf<AccountBalanceEntity?>(null)
    }
    // Pre-select the subscription's current funding account by (bank, last4).
    // Runs when the async accounts list first resolves, but never once the user
    // has touched the picker — otherwise an accounts tick mid-edit would revert
    // a freshly-picked account while accountChanged stayed true, writing the
    // stale value on save (keyed both on subscription.id keeps the two in sync).
    LaunchedEffect(subscription.id, accounts) {
        if (!accountChanged) {
            selectedAccount = accounts.firstOrNull {
                it.bankName == subscription.bankName &&
                    it.accountLast4 == subscription.accountLast4
            }
        }
    }

    val parsedAmount = remember(amountText) {
        amountText.trim().takeIf { it.isNotEmpty() }?.let {
            try { BigDecimal(it) } catch (_: NumberFormatException) { null }
        }
    }
    // Blank = no end. "Already paid" starts at the count so far and must leave a payment to make.
    var totalPaymentsText by remember { mutableStateOf(subscription.totalPayments?.toString().orEmpty()) }
    var paymentsMadeText by remember {
        mutableStateOf(subscription.paymentsMade.takeIf { subscription.totalPayments != null }?.toString().orEmpty())
    }
    val totalPayments = totalPaymentsText.toIntOrNull()?.takeIf { it > 0 }
    val paymentsMade = paymentsMadeText.toIntOrNull() ?: 0
    val totalPaymentsError = totalPaymentsText.isNotEmpty() && totalPayments == null
    val paymentsMadeError = totalPayments != null && paymentsMade >= totalPayments
    // Optional loan terms of a plan: with both, it gets an EMI schedule.
    var loanPrincipalText by remember { mutableStateOf(subscription.loanPrincipal?.toPlainString().orEmpty()) }
    var interestRateText by remember { mutableStateOf(subscription.interestRate?.toPlainString().orEmpty()) }
    val loanPrincipal = loanPrincipalText.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    val interestRate = interestRateText.toBigDecimalOrNull()?.takeIf { it.signum() >= 0 && it <= BigDecimal(100) }
    val interestRateError = totalPayments != null && interestRateText.isNotEmpty() && interestRate == null
    val suggestedEmi = if (totalPayments != null && loanPrincipal != null && interestRate != null) {
        EmiSchedule.emiAmount(loanPrincipal, interestRate, totalPayments, billingCycle)
    } else null
    val isValid = merchantName.isNotBlank() &&
        parsedAmount != null &&
        parsedAmount > BigDecimal.ZERO &&
        !totalPaymentsError && !paymentsMadeError && !interestRateError &&
        (!parsedCycle.isCustom || customCycleCountInput.toLongOrNull()?.let {
            it in 1..Int.MAX_VALUE.toLong()
        } == true)

    // Sums typed into the amount ("499+50"), with the operator row above the keyboard.
    val amountEntry = rememberAmountEntry(
        amountText,
        { typed -> amountText = typed.filter { c -> c.isDigit() || c == '.' } },
        subscription.currency
    )
    val amountSum = amountEntry.sumHint

    // Upstream's form sheet on our chrome (#1592): the title on top, Cancel / Save pinned
    // under the scrolling fields, and no swipe away: a long form with edits in it
    // shouldn't be thrown out by a stray drag (Cancel, back and the scrim still close it).
    PennyWiseFormSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.subscriptions_edit_title),
        swipeToDismiss = false,
        actions = {
            FormSheetButtons(
                dismissText = stringResource(R.string.subscriptions_action_cancel),
                confirmText = stringResource(R.string.subscriptions_edit_save),
                // Read the fields at the tap: a Save in the same frame as an edit gets the edit.
                onConfirm = withCommittedText {
                    amountText.trim().toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.let { amt ->
                        onSave(
                            merchantName, amt, nextDate, category, billingCycle, selectedAccount, accountChanged,
                            totalPayments, paymentsMade,
                            loanPrincipal.takeIf { totalPayments != null },
                            interestRate.takeIf { totalPayments != null },
                        )
                    }
                },
                confirmEnabled = isValid && !amountEntry.isUnfinished && amountSum?.isError != true,
            )
        },
    ) {
            TonalTextField(
                value = merchantName,
                onValueChange = { merchantName = it },
                label = stringResource(R.string.subscriptions_edit_name),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            TextField(
                state = amountEntry.state,
                inputTransformation = amountEntry.inputTransformation,
                label = {
                    Text(
                        stringResource(R.string.subscriptions_edit_amount, subscription.currency),
                        fontWeight = FontWeight.SemiBold
                    )
                },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                ),
                supportingText = amountSum.orSupporting(),
                shape = MaterialTheme.shapes.large,
                colors = tonalTextFieldColors(),
                modifier = Modifier.fillMaxWidth().then(amountEntry.modifier),
                isError = amountSum?.isError == true || parsedAmount == null || parsedAmount <= BigDecimal.ZERO
            )
            AccountPickerField(
                label = stringResource(R.string.subscriptions_edit_next_date),
                value = nextDate?.format(AppDates.dateFormatter()) ?: stringResource(R.string.subscriptions_edit_tap_to_set),
                trailingIcon = Iconax.Calendar,
                onClick = { showDatePicker = true },
            )
            ExposedDropdownMenuBox(
                expanded = showBillingCycleMenu,
                onExpandedChange = { showBillingCycleMenu = it },
            ) {
                TonalTextField(
                    value = if (parsedCycle.isCustom) {
                        stringResource(R.string.subscription_cycle_custom)
                    } else {
                        subscriptionBillingCycleLabel(billingCycle)
                    },
                    onValueChange = {},
                    readOnly = true,
                    label = stringResource(R.string.subscription_cycle_billing_cycle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = showBillingCycleMenu)
                    },
                )
                ExposedDropdownMenu(
                    expanded = showBillingCycleMenu,
                    onDismissRequest = { showBillingCycleMenu = false },
                    shape = MaterialTheme.shapes.large,
                    containerColor = MenuDefaults.containerColor,
                ) {
                    listOf(
                        "Weekly" to R.string.subscription_cycle_weekly,
                        "Monthly" to R.string.subscription_cycle_monthly,
                        "Quarterly" to R.string.subscription_cycle_quarterly,
                        "Semi-Annual" to R.string.subscription_cycle_semi_annual,
                        "Annual" to R.string.subscription_cycle_annual,
                        "Custom" to R.string.subscription_cycle_custom,
                    ).forEach { (cycle, labelResource) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(labelResource)) },
                            onClick = {
                                if (cycle == "Custom") {
                                    billingCycle = SubscriptionBillingCycle.encodeCustom(
                                        customCycleCount.toLong(),
                                        customCycleUnit,
                                    )
                                } else {
                                    billingCycle = cycle
                                }
                                showBillingCycleMenu = false
                            },
                        )
                    }
                }
            }
            if (parsedCycle.isCustom) {
                CustomBillingCycleEditor(
                    countInput = customCycleCountInput,
                    unit = customCycleUnit,
                    onCountChanged = { input ->
                        customCycleCountInput = input
                        input.toLongOrNull()?.takeIf { it > 0 }?.let { count ->
                            customCycleCount = count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                            billingCycle = SubscriptionBillingCycle.encodeCustom(count, customCycleUnit)
                        }
                    },
                    onUnitChanged = { unit ->
                        customCycleUnit = unit
                        billingCycle = SubscriptionBillingCycle.encodeCustom(customCycleCount.toLong(), unit)
                    },
                )
            }
            TonalTextField(
                value = category,
                onValueChange = { category = it },
                label = stringResource(R.string.subscriptions_edit_category),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            // Ends after N payments (#1061). Scheduled income is booked without counting, so expenses only.
            if (subscription.direction == SubscriptionDirection.EXPENSE) {
                TonalTextField(
                    value = totalPaymentsText,
                    onValueChange = { totalPaymentsText = it.filter { c -> c.isDigit() }.take(3) },
                    label = stringResource(R.string.subscriptions_edit_ends_after),
                    isError = totalPaymentsError,
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (totalPaymentsText.isNotEmpty()) {
                    TonalTextField(
                        value = paymentsMadeText,
                        onValueChange = { paymentsMadeText = it.filter { c -> c.isDigit() }.take(3) },
                        label = stringResource(R.string.add_sub_already_paid),
                        supportingText = if (paymentsMadeError) stringResource(R.string.add_sub_already_paid_error) else null,
                        isError = paymentsMadeError,
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TonalTextField(
                        value = loanPrincipalText,
                        onValueChange = { v ->
                            val f = v.filter { c -> c.isDigit() || c == '.' }
                            if (f.count { it == '.' } <= 1) loanPrincipalText = f
                        },
                        label = stringResource(R.string.add_sub_loan_amount),
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TonalTextField(
                        value = interestRateText,
                        onValueChange = { v ->
                            val f = v.filter { c -> c.isDigit() || c == '.' }.take(6)
                            if (f.count { it == '.' } <= 1) interestRateText = f
                        },
                        label = stringResource(R.string.add_sub_interest_rate),
                        supportingText = if (interestRateError) stringResource(R.string.add_sub_interest_rate_error) else null,
                        isError = interestRateError,
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    // Offer, never overwrite: the amount only changes on a tap.
                    if (suggestedEmi != null && parsedAmount?.compareTo(suggestedEmi) != 0) {
                        TextButton(
                            onClick = { amountText = suggestedEmi.toPlainString() },
                            shapes = ButtonDefaults.shapes()
                        ) {
                            Text(
                                stringResource(
                                    R.string.add_sub_use_emi,
                                    CurrencyFormatter.formatCurrency(suggestedEmi, subscription.currency)
                                )
                            )
                        }
                    }
                }
            }

            // Funding account (#570). Marking this subscription paid moves
            // the chosen account's balance; "No account" keeps it unlinked.
            Box(modifier = Modifier.fillMaxWidth()) {
                AccountPickerField(
                    label = stringResource(R.string.subscriptions_edit_paid_from),
                    value = selectedAccount?.displayLabel ?: stringResource(R.string.subscriptions_edit_no_account),
                    trailingIcon = Iconax.Balance,
                    onClick = { showAccountMenu = true },
                )
                PennyWiseDropdownMenu(
                    expanded = showAccountMenu,
                    onDismissRequest = { showAccountMenu = false }
                ) {
                    SelectableDropdownMenuItem(
                        selected = selectedAccount == null,
                        shapes = MenuDefaults.itemShape(0, 1),
                        colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                        text = { Text(stringResource(R.string.subscriptions_edit_no_account)) },
                        onClick = {
                            selectedAccount = null
                            accountChanged = true
                            showAccountMenu = false
                        },
                        leadingIcon = { Icon(Iconax.CloseCircle, contentDescription = null) },
                        selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) }
                    )
                    HorizontalDivider()
                    accounts.forEachIndexed { index, account ->
                        SelectableDropdownMenuItem(
                            selected = selectedAccount?.id == account.id,
                            shapes = MenuDefaults.itemShape(index, accounts.size),
                            colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                            text = {
                                Column {
                                    Text(account.displayLabel)
                                    Text(
                                        CurrencyFormatter.formatCurrency(account.balance, account.currency),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                selectedAccount = account
                                accountChanged = true
                                showAccountMenu = false
                            },
                            leadingIcon = {
                                Icon(
                                    account.getAccountType().icon,
                                    contentDescription = null
                                )
                            },
                            selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) }
                        )
                    }
                }
            }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = nextDate?.toEpochDay()?.times(86_400_000)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        nextDate = LocalDate.ofEpochDay(millis / 86_400_000)
                    }
                    showDatePicker = false
                }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.subscriptions_action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.subscriptions_action_cancel)) }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun SubscriptionItemSkeleton(
    modifier: Modifier = Modifier
) {
    TransactionItemSkeleton(modifier = modifier)
}

/** The name without leading emoji, symbols and spaces; unchanged if nothing else is left. */
internal fun String.withoutLeadingSymbols(): String =
    dropWhile { !it.isLetterOrDigit() }.ifBlank { this }

/**
 * The ids of plans that share their name and billing cycle with another plan in [plans]:
 * on screen those rows would be identical apart from a masked amount (#307).
 */
internal fun lookAlikeSubscriptionIds(plans: List<SubscriptionEntity>): Set<Long> =
    plans.groupBy { it.merchantName.trim().lowercase() to it.billingCycle }
        .values
        .filter { it.size > 1 }
        .flatMap { group -> group.map { it.id } }
        .toSet()

/** What tells a look-alike plan apart: its account ("Bank ••1234"), else when it was added. */
@Composable
private fun subscriptionIdentityLine(subscription: SubscriptionEntity): String {
    val bank = subscription.bankName?.takeIf { it.isNotBlank() }
    val last4 = subscription.accountLast4?.takeIf { it.isNotBlank() }
    return when {
        bank != null && last4 != null -> stringResource(R.string.subscriptions_identity_account, "$bank ••$last4")
        bank != null -> stringResource(R.string.subscriptions_identity_account, bank)
        last4 != null -> stringResource(R.string.subscriptions_identity_account, "••$last4")
        else -> stringResource(
            R.string.subscriptions_identity_added,
            subscription.createdAt.toLocalDate().format(AppDates.dateFormatter())
        )
    }
}

/** How long the bill the screen was opened on stays tinted. */
private const val FOCUS_HIGHLIGHT_MILLIS = 1500L

/** How long a focused bill waits for its row to be laid out before scrolling anyway. */
private const val FOCUS_SETTLE_MILLIS = 2000L

/**
 * Index of [billId] in the Bills list, null when it isn't listed. Mirrors the list's
 * items: Plan's switch, the summary, the suggestions header and list, then each
 * section's header and its bills (costs, then income plans).
 */
internal fun billIndex(
    billId: Long,
    hasPlanSwitch: Boolean,
    hasSuggestions: Boolean,
    bills: List<SubscriptionEntity>,
): Int? {
    var index = 0
    if (hasPlanSwitch) index++
    index++ // summary
    if (hasSuggestions) index += 2
    val (income, costs) = bills.partition { it.direction == SubscriptionDirection.INCOME }
    for (section in listOf(costs, income)) {
        if (section.isEmpty()) continue
        index++ // section header
        val at = section.indexOfFirst { it.id == billId }
        if (at >= 0) return index + at
        index += section.size
    }
    return null
}
