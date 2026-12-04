package com.pennywiseai.tracker.presentation.goals

import com.pennywiseai.tracker.domain.goals.toAmountIn
import com.pennywiseai.tracker.ui.icons.iconax.Grid2
import com.pennywiseai.tracker.utils.toUtcDate
import com.pennywiseai.tracker.utils.toUtcMillis
import com.pennywiseai.tracker.widget.WidgetPinning
import androidx.compose.ui.platform.LocalContext
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.domain.goals.crossedMilestone
import androidx.compose.ui.platform.LocalResources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.annotation.StringRes
import com.pennywiseai.tracker.ui.components.celebration.Celebration
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.GoalContributionEntity
import com.pennywiseai.tracker.data.repository.GoalDetail
import com.pennywiseai.tracker.data.repository.GoalProgress
import com.pennywiseai.tracker.data.repository.GoalStatus
import com.pennywiseai.tracker.domain.goals.monthlyDisplay
import com.pennywiseai.tracker.presentation.accounts.AccountMenuItem
import com.pennywiseai.tracker.presentation.add.addFieldColors
import com.pennywiseai.tracker.presentation.people.PeopleTonalActionButton
import com.pennywiseai.tracker.ui.components.GoalRing
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.ArchiveBook
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Repeat
import com.pennywiseai.tracker.ui.icons.iconax.Share
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.money
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.ui.theme.tabular
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.math.BigDecimal
import java.time.LocalDate

/** Which money sheet is open. */
private sealed interface MoneySheetMode {
    data object Add : MoneySheetMode
    data object TakeOut : MoneySheetMode
    data class Edit(val contribution: GoalContributionEntity) : MoneySheetMode
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GoalDetailScreen(
    onNavigateBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenGoal: (Long) -> Unit,
    onOpenTransaction: (Long) -> Unit = {},
    onShare: (Long) -> Unit = {},
    viewModel: GoalDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val merchants by viewModel.merchants.collectAsStateWithLifecycle()
    val sheet by viewModel.sheet.collectAsStateWithLifecycle()
    val celebrate by viewModel.celebrate.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf<MoneySheetMode?>(null) }
    var showDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state) { if (state is GoalDetailState.Gone) onNavigateBack() }
    // Set only by the user's own Add money; the ring clears it once the new portion settles.
    var addedFrom by remember { mutableStateOf<BigDecimal?>(null) }
    LaunchedEffect(sheet.done) {
        if (sheet.done) { sheet.addedFrom?.let { addedFrom = it }; mode = null; viewModel.resetSheet() }
    }

    val detail = (state as? GoalDetailState.Loaded)?.detail
    val progress = detail?.progress
    fun open(m: MoneySheetMode) { viewModel.resetSheet(); mode = m }

    // Reached by Add money, or in the background since this device last saw it: the first
    // sight cheers. Goals already reached when this device first opened one never do.
    LaunchedEffect(progress?.status) { if (progress?.status == GoalStatus.REACHED) viewModel.onShownReached(progress.goal.uid) }
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    // The 25 / 50 / 75% mark an Add just crossed, said once as the sweep lands. Keyed on the
    // privacy switch too: hiding amounts takes a message already on screen away with the ring.
    var milestone by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(milestone, AmountPrivacy.hidden) {
        val m = milestone ?: return@LaunchedEffect
        if (!AmountPrivacy.hidden) snackbarHostState.showSnackbar(resources.getString(milestoneMessage(m)))
        milestone = null
    }

    val hazeState = remember { HazeState() }

    Box(Modifier.fillMaxSize()) {
        PennyWiseScaffold(
            containerColor = Color.Transparent,
            title = progress?.goal?.name.orEmpty(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            onNavigateBack = onNavigateBack,
            backContentDescription = stringResource(R.string.goal_back),
            actions = {
                if (progress != null) {
                    PeopleTonalActionButton(
                        onClick = { onShare(progress.goal.id) },
                        icon = Iconax.Share,
                        contentDescription = stringResource(R.string.goal_share),
                    )
                    GoalOverflowMenu(
                        progress = progress,
                        onEdit = { onEdit(progress.goal.id) },
                        onRepeat = { viewModel.repeatForNextYear(onCreated = onOpenGoal) },
                        onArchive = { viewModel.setArchived(progress.status != GoalStatus.ARCHIVED) },
                        onDelete = { showDelete = true },
                    )
                }
            },
            hazeState = hazeState,
        ) { padding ->
            if (detail == null || progress == null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) { LoadingIndicator() }
                return@PennyWiseScaffold
            }
            GoalDetailContent(
                detail = detail,
                padding = padding,
                hazeState = hazeState,
                onAdd = { open(MoneySheetMode.Add) },
                onTakeOut = { open(MoneySheetMode.TakeOut) },
                addedFrom = addedFrom,
                onAddedSettled = {
                    val from = addedFrom
                    addedFrom = null
                    // Not while amounts are hidden: the ring, and with it how far along the goal is,
                    // is hidden then too.
                    if (from != null && !AmountPrivacy.hidden) {
                        crossedMilestone(from, progress.saved, progress.goal.targetAmount)?.let { milestone = it }
                    }
                },
                merchants = merchants,
                // A row taken from a transaction opens it; the rest open the edit sheet.
                onContribution = { c -> c.transactionId?.let(onOpenTransaction) ?: open(MoneySheetMode.Edit(c)) },
            )
        }
        Celebration(play = celebrate, onFinished = viewModel::onCelebrated)
    }

    val goal = progress?.goal
    mode?.let { m ->
        if (goal == null) return@let
        MoneySheet(
            mode = m,
            goalCurrency = goal.currency,
            saved = progress.saved,
            state = sheet,
            onDismiss = { mode = null },
            onSave = { amount, currency, date, note, manual ->
                when (m) {
                    MoneySheetMode.Add -> viewModel.saveMovement(false, amount, currency, date, note, manual)
                    MoneySheetMode.TakeOut -> viewModel.saveMovement(true, amount, currency, date, note, manual)
                    is MoneySheetMode.Edit -> viewModel.saveContributionEdit(m.contribution, amount, date, note)
                }
            },
            onDelete = (m as? MoneySheetMode.Edit)?.let { e -> { viewModel.deleteContribution(e.contribution.id); mode = null } },
        )
    }

    if (showDelete && goal != null) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.goal_delete_title, goal.name),
            message = stringResource(R.string.goal_delete_message),
            confirmLabel = stringResource(R.string.goal_menu_delete),
            onConfirm = { showDelete = false; viewModel.delete() },
            dismissLabel = stringResource(R.string.goal_action_cancel),
            onDismiss = { showDelete = false },
            icon = Iconax.Trash,
            destructive = true,
        )
    }
}

@Composable
private fun GoalOverflowMenu(
    progress: GoalProgress,
    onEdit: () -> Unit,
    onRepeat: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val canPin = remember { WidgetPinning.isSupported(context) }
    val archived = progress.status == GoalStatus.ARCHIVED
    // Repeat fits a goal that has run its course: Reached, or Missed.
    val canRepeat = progress.status == GoalStatus.REACHED || progress.status == GoalStatus.MISSED
    Box {
        PeopleTonalActionButton(
            onClick = { open = true },
            icon = Icons.Rounded.MoreVert,
            contentDescription = stringResource(R.string.goal_more),
        )
        PennyWiseDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AccountMenuItem(
                text = stringResource(R.string.goal_menu_edit),
                icon = Iconax.Edit2,
                onClick = { open = false; onEdit() },
            )
            if (canRepeat) {
                AccountMenuItem(
                    text = stringResource(R.string.goal_menu_repeat),
                    icon = Iconax.Repeat,
                    onClick = { open = false; onRepeat() },
                )
            }
            AccountMenuItem(
                text = stringResource(if (archived) R.string.goal_menu_unarchive else R.string.goal_menu_archive),
                icon = Iconax.ArchiveBook,
                onClick = { open = false; onArchive() },
            )
            // The widget shows only goals that aren't archived; an archived one would read "Goal removed".
            if (canPin && !archived) {
                AccountMenuItem(
                    text = stringResource(R.string.widget_add_to_home_screen),
                    icon = Iconax.Grid2,
                    onClick = { open = false; WidgetPinning.pinGoalWidget(context, progress.goal.id) },
                )
            }
            AccountMenuItem(
                text = stringResource(R.string.goal_menu_delete),
                icon = Iconax.Trash,
                onClick = { open = false; onDelete() },
                destructive = true,
            )
        }
    }
}

@Composable
private fun GoalDetailContent(
    detail: GoalDetail,
    padding: PaddingValues,
    hazeState: HazeState,
    onAdd: () -> Unit,
    onTakeOut: () -> Unit,
    addedFrom: BigDecimal?,
    onAddedSettled: () -> Unit,
    merchants: Map<Long, String>,
    onContribution: (GoalContributionEntity) -> Unit,
) {
    val progress = detail.progress
    val goal = progress.goal
    val currency = goal.currency
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .hazeSource(hazeState)
            .background(MaterialTheme.colorScheme.background)
            .overScrollVertical(),
        contentPadding = PaddingValues(
            start = Dimensions.Padding.content,
            end = Dimensions.Padding.content,
            top = Dimensions.Padding.content + padding.calculateTopPadding(),
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                Spacing.Layout.scrollBottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        flingBehavior = rememberOverscrollFlingBehavior { listState },
    ) {
        item {
            com.pennywiseai.tracker.ui.components.cards.GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    GoalRing(
                        progress,
                        Dimensions.Component.goalRingLarge,
                        Dimensions.Component.goalRingLargeStroke,
                        addedFrom = addedFrom,
                        onAddedSettled = onAddedSettled,
                        milestones = true,
                    ) { percent ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.budgets_percent, percent), style = MaterialTheme.typography.headlineMedium.tabular())
                            Text(
                                CurrencyFormatter.formatCurrency(progress.saved, currency),
                                style = PennyWiseText.amountSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        stringResource(
                            R.string.goals_amount_of,
                            CurrencyFormatter.formatCurrency(progress.saved, currency),
                            CurrencyFormatter.formatCurrency(goal.targetAmount, currency),
                        ),
                        style = MaterialTheme.typography.titleMedium.money(),
                    )
                    GoalStatusPill(progress)
                    if (progress.over.signum() > 0) {
                        Text(
                            stringResource(R.string.goal_detail_over, CurrencyFormatter.formatCurrency(progress.over, currency)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.success,
                        )
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                StatTile(stringResource(R.string.goal_detail_left), CurrencyFormatter.formatCurrency(progress.left, currency), Modifier.weight(1f))
                StatTile(stringResource(R.string.goal_detail_per_month), CurrencyFormatter.formatCurrency(progress.monthlyDisplay(), currency), Modifier.weight(1f))
            }
        }
        item {
            GroupedList {
                GroupedRow(position = ListItemPosition.Single) {
                    Icon(Iconax.Calendar, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    RowLabels(title = stringResource(R.string.goal_edit_due), subtitle = goal.dueDate.format(goalDateFormat))
                    Text(
                        text = when (progress.status) {
                            GoalStatus.MISSED -> stringResource(R.string.goals_missed_by, CurrencyFormatter.formatCurrency(progress.left, currency))
                            GoalStatus.REACHED -> stringResource(R.string.goals_reached)
                            else -> goalTimeLabel(progress)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = when (progress.status) {
                            GoalStatus.MISSED -> MaterialTheme.colorScheme.error
                            GoalStatus.REACHED -> MaterialTheme.colorScheme.success
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Button(
                    colors = pennyWiseWideButtonColors(),
                    onClick = onAdd,
                    modifier = Modifier
                        .weight(1f)
                        .height(Dimensions.Component.listItemMinHeight),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.padding(end = Spacing.xs))
                    Text(stringResource(R.string.goal_add_money))
                }
                FilledTonalButton(
                    onClick = onTakeOut,
                    enabled = progress.saved.signum() > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(Dimensions.Component.listItemMinHeight),
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.padding(end = Spacing.xs))
                    Text(stringResource(R.string.goal_take_out))
                }
            }
        }
        item { SectionHeaderV2(title = stringResource(R.string.goal_detail_history), topSpacing = Spacing.sm) }
        val rows = detail.contributions
        val hasAlreadySaved = goal.alreadySaved.signum() > 0
        if (rows.isEmpty() && !hasAlreadySaved) {
            item {
                Text(
                    stringResource(R.string.goal_detail_history_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            item {
                val total = rows.size + if (hasAlreadySaved) 1 else 0
                GroupedList {
                    rows.forEachIndexed { i, c ->
                        ContributionRow(c, currency, c.transactionId?.let(merchants::get), ListItemPosition.from(i, total)) { onContribution(c) }
                    }
                    if (hasAlreadySaved) {
                        GroupedRow(position = ListItemPosition.from(total - 1, total)) {
                            RowLabels(
                                title = stringResource(R.string.goal_edit_already_saved),
                                subtitle = goal.createdAt.toLocalDate().format(goalDateFormat),
                            )
                            Text(
                                CurrencyFormatter.signed("+", CurrencyFormatter.formatCurrency(goal.alreadySaved, currency)),
                                style = PennyWiseText.amountRow,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Add money / Take out as an M3 Expressive button group: the pressed button
 * widens and its neighbour yields (spatial spring). Each button keeps half the
 * row at rest and wraps its label rather than clipping at large font scales.
 */
@Composable
private fun MoneyButtons(canTakeOut: Boolean, onAdd: () -> Unit, onTakeOut: () -> Unit) {
    val addLabel = stringResource(R.string.goal_add_money)
    val takeOutLabel = stringResource(R.string.goal_take_out)
    ButtonGroup(
        overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        customItem(
            buttonGroupContent = {
                val interaction = remember { MutableInteractionSource() }
                Button(
                    colors = pennyWiseWideButtonColors(),
                    onClick = onAdd,
                    modifier = Modifier.weight(1f).animateWidth(interaction).heightIn(min = Dimensions.Component.minTouchTarget),
                    interactionSource = interaction,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.padding(end = Spacing.xs))
                    Text(addLabel, textAlign = TextAlign.Center)
                }
            },
            menuContent = { state ->
                DropdownMenuItem(text = { Text(addLabel) }, onClick = { state.dismiss(); onAdd() })
            },
        )
        customItem(
            buttonGroupContent = {
                val interaction = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = onTakeOut,
                    enabled = canTakeOut,
                    modifier = Modifier.weight(1f).animateWidth(interaction).heightIn(min = Dimensions.Component.minTouchTarget),
                    interactionSource = interaction,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.padding(end = Spacing.xs))
                    Text(takeOutLabel, textAlign = TextAlign.Center)
                }
            },
            menuContent = { state ->
                DropdownMenuItem(text = { Text(takeOutLabel) }, enabled = canTakeOut, onClick = { state.dismiss(); onTakeOut() })
            },
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    com.pennywiseai.tracker.ui.components.cards.GlassCard(modifier = modifier, contentPadding = Dimensions.Padding.cardCompact) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = PennyWiseText.amountMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ContributionRow(c: GoalContributionEntity, currency: String, merchant: String?, position: ListItemPosition, onClick: () -> Unit) {
    val withdrawal = c.amount.signum() < 0
    val subtitle = buildList {
        add(c.date.format(goalDateFormat))
        if (c.originalAmount != null && c.originalCurrency != null && !c.originalCurrency.equals(currency, ignoreCase = true)) {
            add(stringResource(R.string.goal_converted_from, CurrencyFormatter.formatCurrency(c.originalAmount.abs(), c.originalCurrency)))
        }
        c.note?.let(::add)
    }.joinToString(" · ")
    GroupedRow(position = position, onClick = onClick) {
        RowLabels(
            title = merchant ?: stringResource(if (withdrawal) R.string.goal_withdrawal else R.string.goal_contribution),
            subtitle = subtitle,
        )
        Text(
            CurrencyFormatter.signed(if (withdrawal) "-" else "+", CurrencyFormatter.formatCurrency(c.amount.abs(), currency)),
            style = PennyWiseText.amountRow,
            color = if (withdrawal) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.success,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoneySheet(
    mode: MoneySheetMode,
    goalCurrency: String,
    saved: BigDecimal,
    state: MoneySheetState,
    onDismiss: () -> Unit,
    onSave: (amount: BigDecimal?, currency: String, date: LocalDate, note: String, manual: BigDecimal?) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val existing = (mode as? MoneySheetMode.Edit)?.contribution
    var amount by rememberSaveable { mutableStateOf(existing?.amount?.abs()?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var currency by rememberSaveable { mutableStateOf(goalCurrency) }
    var date by remember { mutableStateOf(existing?.date ?: LocalDate.now()) }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var manual by rememberSaveable { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    val askManual = state.error == MoneyError.NO_RATE || manual.isNotEmpty()
    val isWithdrawal = mode == MoneySheetMode.TakeOut || (existing != null && existing.amount.signum() < 0)
    val title = when (mode) {
        MoneySheetMode.Add -> R.string.goal_add_money
        MoneySheetMode.TakeOut -> R.string.goal_take_out
        is MoneySheetMode.Edit -> if (isWithdrawal) R.string.goal_edit_withdrawal else R.string.goal_edit_contribution
    }
    // An edited withdrawal can grow by what's saved plus what it already took out.
    val withdrawLimit = if (existing != null) saved + existing.amount.abs() else saved

    com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.lg)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(stringResource(title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            if (isWithdrawal) {
                Text(
                    stringResource(R.string.goal_money_saved_so_far, CurrencyFormatter.formatCurrency(saved, goalCurrency)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
                CurrencyField(
                    currency = currency,
                    enabled = existing == null,
                    onSelect = { currency = it; manual = "" },
                    modifier = Modifier.weight(0.4f),
                )
                val amountError = when (state.error) {
                    MoneyError.AMOUNT_INVALID -> stringResource(R.string.goal_money_error_amount)
                    MoneyError.MORE_THAN_SAVED -> stringResource(
                        R.string.goal_money_error_more_than_saved, CurrencyFormatter.formatCurrency(withdrawLimit, goalCurrency)
                    )
                    else -> null
                }
                TextField(
                    value = amount,
                    onValueChange = { if (it.matches(amountInput(currency))) amount = it },
                    label = { Text(stringResource(R.string.goal_money_amount), fontWeight = FontWeight.SemiBold) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amountError != null,
                    supportingText = amountError?.let { { Text(it) } },
                    shape = ListItemPosition.Single.toShape(),
                    colors = addFieldColors(),
                    modifier = Modifier.weight(0.6f),
                )
            }
            if (askManual && !currency.equals(goalCurrency, ignoreCase = true)) {
                Text(
                    stringResource(R.string.goal_money_no_rate, currency, goalCurrency),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextField(
                    value = manual,
                    onValueChange = { if (it.matches(amountInput(goalCurrency))) manual = it },
                    label = { Text(stringResource(R.string.goal_money_converted, goalCurrency), fontWeight = FontWeight.SemiBold) },
                    prefix = { Text(CurrencyFormatter.getCurrencySymbol(goalCurrency)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = ListItemPosition.Single.toShape(),
                    colors = addFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
                GoalDateField(
                    label = stringResource(R.string.goal_money_date),
                    date = date,
                    shape = ListItemPosition.Top.toShape(),
                    onClick = { showDatePicker = true },
                )
                TextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.goal_money_note), fontWeight = FontWeight.SemiBold) },
                    leadingIcon = { Icon(Iconax.DocumentText2, contentDescription = null) },
                    singleLine = true,
                    shape = ListItemPosition.Bottom.toShape(),
                    colors = addFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.error == MoneyError.FAILED) {
                Text(stringResource(R.string.goal_money_error_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.goal_contribution_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                Box(Modifier.weight(1f))
                Button(
                    onClick = { onSave(amount.toAmountIn(currency), currency, date, note, manual.toAmountIn(goalCurrency)?.takeIf { it.signum() > 0 }) },
                    enabled = !state.saving && isManualAmountOk(manual, goalCurrency),
                    modifier = Modifier.height(Dimensions.Component.minTouchTarget),
                ) { Text(stringResource(R.string.goal_money_save)) }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = date.toUtcMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { date = it.toUtcDate() }
                    showDatePicker = false
                }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.goal_action_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.goal_action_cancel)) } },
        ) { DatePicker(state = pickerState) }
    }
}

/** What the goal screen says when an Add crosses [milestone] (25, 50 or 75). */
@StringRes
private fun milestoneMessage(milestone: Int): Int = when (milestone) {
    25 -> R.string.goal_milestone_quarter
    50 -> R.string.goal_milestone_half
    else -> R.string.goal_milestone_three_quarters
}
