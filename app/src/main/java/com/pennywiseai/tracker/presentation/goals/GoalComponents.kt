package com.pennywiseai.tracker.presentation.goals

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.repository.GoalProgress
import com.pennywiseai.tracker.data.repository.GoalStatus
import com.pennywiseai.tracker.domain.goals.GoalPill
import com.pennywiseai.tracker.domain.goals.GoalTone
import com.pennywiseai.tracker.domain.goals.percent
import com.pennywiseai.tracker.domain.goals.pill
import com.pennywiseai.tracker.domain.goals.tone
import com.pennywiseai.tracker.ui.components.GoalRing
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.mascot.Mascot
import com.pennywiseai.tracker.ui.components.mascot.MascotShape
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.components.statusLine
import com.pennywiseai.tracker.ui.components.toColorOr
import com.pennywiseai.tracker.ui.icons.iconax.ArchiveBook
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.ui.theme.tabular
import com.pennywiseai.tracker.ui.theme.warning
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.time.format.DateTimeFormatter

internal val goalDateFormat: DateTimeFormatter get() = AppDates.dateFormatter()

@Composable
internal fun GoalProgress.color(): Color = goal.color.toColorOr(MaterialTheme.colorScheme.primary)

/** The one pill a goal shows: per month, Behind, Reached, Missed by or Archived. */
@Composable
fun GoalStatusPill(progress: GoalProgress, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val currency = progress.goal.currency
    val (text, content) = when (val pill = progress.pill()) {
        GoalPill.Reached -> stringResource(R.string.goals_reached) to scheme.success
        is GoalPill.MissedBy -> stringResource(R.string.goals_missed_by, CurrencyFormatter.formatCurrency(pill.amount, currency)) to scheme.error
        is GoalPill.Behind -> stringResource(R.string.goals_behind, CurrencyFormatter.formatCurrency(pill.amount, currency)) to scheme.warning
        is GoalPill.PerMonth -> stringResource(R.string.goals_per_month, CurrencyFormatter.formatCurrency(pill.amount, currency)) to scheme.primary
        GoalPill.Archived -> stringResource(R.string.goals_archived) to scheme.onSurfaceVariant
    }
    val container = when (progress.pill()) {
        GoalPill.Archived -> scheme.surfaceContainerHighest
        else -> content.copy(alpha = Dimensions.Alpha.divider).compositeOver(scheme.surface)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = content,
        maxLines = 1,
        modifier = modifier
            .background(container, CircleShape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
    )
}

/** "5 months left" while in progress, else the due date. */
@Composable
fun goalTimeLabel(progress: GoalProgress): String =
    if (progress.status == GoalStatus.IN_PROGRESS) {
        pluralStringResource(R.plurals.goals_months_left, progress.monthsLeft, progress.monthsLeft)
    } else {
        stringResource(R.string.goals_due_on, progress.goal.dueDate.format(goalDateFormat))
    }

@Composable
private fun GoalTone.color(): Color = when (this) {
    GoalTone.SUCCESS -> MaterialTheme.colorScheme.success
    GoalTone.WARNING -> MaterialTheme.colorScheme.warning
    GoalTone.ERROR -> MaterialTheme.colorScheme.error
    GoalTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * Home's Goals card (#914): up to [maxGoals] goals in the order given (soonest
 * due first, Reached last). Cashiro glass recipe, header-less like the
 * Subscriptions and Lent / Borrowed cards: it names itself in its first row and
 * offers "View all" (Budgets, where goals live); each goal row opens that goal.
 */
@Composable
fun GoalsHomeCard(
    goals: List<GoalProgress>,
    onOpenGoal: (Long) -> Unit,
    modifier: Modifier = Modifier,
    maxGoals: Int = 3,
    onViewAll: (() -> Unit)? = null,
    blurEffects: Boolean = false,
    hazeState: dev.chrisbanes.haze.HazeState? = null,
    // False when the caller puts a section header above the card (Home), so the
    // "Goals" title sits outside like the Groups and Insights headers.
    showHeader: Boolean = true,
) {
    val context = LocalContext.current
    val shown = goals.take(maxGoals)
    com.pennywiseai.tracker.ui.components.cards.GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(Dimensions.Glass.heroRadius),
        blurEffects = blurEffects,
        hazeState = hazeState,
        contentPadding = Spacing.md,
    ) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.home_section_goals),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = Dimensions.Alpha.subtitle),
                    modifier = Modifier.weight(1f),
                )
                if (onViewAll != null) {
                    TextButton(onClick = onViewAll) {
                        Text(stringResource(R.string.home_view_all), style = MaterialTheme.typography.labelLarge)
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(Dimensions.Icon.small),
                        )
                    }
                }
            }
        }
        shown.forEach { progress ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(Spacing.md))
                    .clickable { onOpenGoal(progress.goal.id) }
                    .padding(horizontal = Spacing.sm, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                GoalRing(progress, Dimensions.Component.goalRingSmall, Dimensions.Component.goalRingSmallStroke) {}
                RowLabels(
                    title = progress.goal.name,
                    subtitle = progress.statusLine(context),
                    subtitleColor = progress.tone().color(),
                    subtitleMaxLines = 1,
                )
                Text(
                    text = stringResource(R.string.budgets_percent, progress.percent()),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun GoalCard(progress: GoalProgress, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val goal = progress.goal
    // Plain Cashiro glass, as on every other card: the goal's colour lives in the
    // ring. A tinted fill turned a dark goal colour into a navy card, and a
    // coloured rim read as an odd outline no other card had.
    com.pennywiseai.tracker.ui.components.cards.GlassCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            GoalRing(progress, Dimensions.Component.goalRing, Dimensions.Component.goalRingStroke) { percent ->
                Text(
                    text = stringResource(R.string.budgets_percent, percent),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = goal.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.goals_amount_of,
                        CurrencyFormatter.formatCurrency(progress.saved, goal.currency),
                        CurrencyFormatter.formatCurrency(goal.targetAmount, goal.currency),
                    ),
                    style = PennyWiseText.amountSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    GoalStatusPill(progress)
                    Text(
                        text = goalTimeLabel(progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * The Goals section at the top of the Budgets screen (#914). With no goals, its
 * empty card shows the jar [mascot], or a plain icon where another mascot already
 * has the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsSection(
    onOpenGoal: (Long) -> Unit,
    onCreateGoal: () -> Unit,
    modifier: Modifier = Modifier,
    createOnOpen: Boolean = false,
    mascot: Boolean = true,
    // Off under Plan, whose switch already says Goals.
    showTitle: Boolean = true,
    viewModel: GoalsViewModel = hiltViewModel(),
) {
    val goals by viewModel.activeGoals.collectAsStateWithLifecycle()
    val archived by viewModel.archivedGoals.collectAsStateWithLifecycle()
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val active = goals ?: return
    val create = onCreateGoal
    // The goals widget's "+": start "New goal" once.
    LaunchedEffect(createOnOpen) {
        if (createOnOpen) viewModel.createOnOpenOnce(onCreateGoal)
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.Layout.headerToContent)) {
        val newGoal: (@Composable () -> Unit)? = if (active.isNotEmpty()) {
            {
                TextButton(onClick = create, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                    Spacer(Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.goals_new))
                }
            }
        } else null
        if (showTitle) {
            SectionHeaderV2(
                title = stringResource(R.string.goals_section_title),
                topSpacing = Spacing.none,
                action = newGoal,
            )
        } else if (newGoal != null) {
            Box(Modifier.align(Alignment.End)) { newGoal() }
        }
        if (active.isEmpty()) {
            GoalsEmptyCard(onCreate = create, mascot = mascot)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                active.forEach { GoalCard(it, onClick = { onOpenGoal(it.goal.id) }) }
            }
        }
        if (archived.isNotEmpty()) {
            GroupedList {
                GroupedRow(position = ListItemPosition.Single, onClick = { showArchived = true }) {
                    Icon(Iconax.ArchiveBook, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    RowLabels(title = stringResource(R.string.goals_archived_row, archived.size))
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.inline),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showArchived && archived.isNotEmpty()) {
        com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet(
            onDismissRequest = { showArchived = false },
            sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        ) {
            // Scrolls, so a long archive stays reachable.
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimensions.Padding.content)
                    .padding(bottom = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Text(stringResource(R.string.goals_archived_title), style = MaterialTheme.typography.titleMedium)
                GroupedList {
                    archived.forEachIndexed { i, goal ->
                        GroupedRow(
                            position = ListItemPosition.from(i, archived.size),
                            onClick = { showArchived = false; onOpenGoal(goal.goal.id) },
                        ) {
                            RowLabels(
                                title = goal.goal.name,
                                subtitle = stringResource(
                                    R.string.goals_amount_of,
                                    CurrencyFormatter.formatCurrency(goal.saved, goal.goal.currency),
                                    CurrencyFormatter.formatCurrency(goal.goal.targetAmount, goal.goal.currency),
                                ),
                            )
                            TextButton(onClick = { viewModel.unarchive(goal.goal.id) }, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(R.string.goals_unarchive))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GoalsEmptyCard(onCreate: () -> Unit, mascot: Boolean) {
    com.pennywiseai.tracker.ui.components.cards.GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = Dimensions.Padding.card) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            if (mascot) {
                // An empty jar: nothing is saved toward a goal yet.
                Mascot(size = Dimensions.Icon.extraLarge, shape = MascotShape.Jar, interactive = true)
            } else {
                IconTile(
                    icon = Iconax.WalletMoney,
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = Dimensions.Alpha.tonalIconContainer),
                    contentColor = MaterialTheme.colorScheme.primary,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(stringResource(R.string.goals_empty_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.goals_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.size(Spacing.md))
        Button(colors = pennyWiseWideButtonColors(), onClick = onCreate, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.goals_empty_action))
        }
    }
}
