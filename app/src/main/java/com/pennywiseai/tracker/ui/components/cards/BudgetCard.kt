package com.pennywiseai.tracker.ui.components.cards

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.BudgetGroupType
import com.pennywiseai.tracker.data.database.entity.BudgetPeriodType
import com.pennywiseai.tracker.data.repository.BudgetGroupSpending
import com.pennywiseai.tracker.data.repository.CarryGap
import com.pennywiseai.tracker.domain.spending.BudgetRollover
import com.pennywiseai.tracker.domain.spending.budgetPace
import com.pennywiseai.tracker.ui.animations.pwCollapse
import com.pennywiseai.tracker.ui.animations.pwExpand
import com.pennywiseai.tracker.ui.components.toColorOr
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.bestInk
import com.pennywiseai.tracker.ui.theme.money
import com.pennywiseai.tracker.ui.theme.warning
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/*
 * The Cashiro-style budget card family. The Home carousel card below, the
 * Budgets overview card and the Budget detail hero are all assembled from the
 * pieces in this file, so a budget reads as the same card wherever it shows:
 * the budget's colour washed over the surface with a faint rim, a marker and
 * an upper-case tracked name, the daily-left / spent-over-limit figures, a
 * progress track and a centred renewal footer.
 */

/** How strongly the budget's colour rims the card. */
private const val BUDGET_RIM_ALPHA = 0.12f

/** The 1dp rim drawn around a tinted budget card. */
fun budgetRim(color: Color): BorderStroke = BorderStroke(
    width = Dimensions.Component.dividerThickness,
    color = color.copy(alpha = BUDGET_RIM_ALPHA),
)

/**
 * Washes a few soft blobs of [color] over the card, like Cashiro's gradient
 * mesh but static: nothing animates, so it costs no frames and renders
 * identically in screenshots.
 */
fun Modifier.budgetColorWash(color: Color): Modifier = drawBehind {
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.26f), Color.Transparent),
            center = Offset(size.width * 0.12f, size.height * 0.10f),
            radius = size.width * 0.70f,
        ),
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.18f), Color.Transparent),
            center = Offset(size.width * 0.95f, size.height * 0.95f),
            radius = size.width * 0.60f,
        ),
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(size.width * 0.75f, size.height * 0.15f),
            radius = size.width * 0.50f,
        ),
    )
}

/** Semantic colour for a percent-used figure: primary, warning from 70%, error from 90%. */
@Composable
fun budgetStatusColor(percentUsed: Float): Color = when {
    percentUsed >= 90f -> MaterialTheme.colorScheme.error
    percentUsed >= 70f -> MaterialTheme.colorScheme.warning
    else -> MaterialTheme.colorScheme.primary
}

/**
 * The track's fill: the budget's own colour while it is healthy, the semantic
 * status colour once it nears or crosses the limit (so a red budget at 36%
 * does not read as danger).
 */
@Composable
fun budgetBarColor(percentUsed: Float, budgetColor: Color): Color =
    if (percentUsed >= 70f) budgetStatusColor(percentUsed) else budgetColor

/** Marker + upper-case, widely tracked budget name, with optional trailing content. */
@Composable
fun BudgetCardTitle(
    name: String,
    markerColor: Color,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Api,
            contentDescription = null,
            modifier = Modifier.size(Dimensions.Icon.small),
            tint = markerColor,
        )
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text(
            text = name.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

/** The small, upper-case, lightly tracked caption above a figure. */
@Composable
fun BudgetCardCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * The hero pair. On a spending limit the large figure is what is left to spend
 * per day ("per day" means nothing for a target or for expected bills, and
 * nothing is left once the limit is crossed), so those show what is left of
 * the whole budget - or how far over it is - instead. The right-hand pair is
 * spent over limit (or actual over target / expected).
 *
 * Every figure is in the one [currency] the summary was built for; nothing is
 * summed across currencies here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetHeroFigures(
    groupSpending: BudgetGroupSpending,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val budget = groupSpending.group.budget
    val scheme = MaterialTheme.colorScheme
    val isOver = groupSpending.remaining < BigDecimal.ZERO
    val showDaily = budget.groupType == BudgetGroupType.LIMIT &&
        !isOver &&
        groupSpending.dailyAllowance > BigDecimal.ZERO
    val heroLabel = stringResource(
        when {
            showDaily -> R.string.budgets_card_daily_left
            isOver -> R.string.budgets_card_over_label
            else -> R.string.budgets_card_remaining_label
        },
    )
    val heroAmount = when {
        showDaily -> groupSpending.dailyAllowance
        isOver -> groupSpending.remaining.abs()
        else -> groupSpending.remaining.coerceAtLeast(BigDecimal.ZERO)
    }
    val pairLabel = stringResource(
        when (budget.groupType) {
            BudgetGroupType.LIMIT -> R.string.budgets_card_spent_limit
            BudgetGroupType.EXPECTED -> R.string.budgets_card_spent_expected
            BudgetGroupType.TARGET -> R.string.budgets_card_actual_target
        },
    )

    // FlowRow: when there is no room (narrow card, large font) the right-hand
    // figures wrap below instead of squeezing the hero.
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        itemVerticalAlignment = Alignment.Bottom,
    ) {
        Column {
            BudgetCardCaption(text = heroLabel)
            Text(
                text = CurrencyFormatter.formatCurrency(heroAmount, currency),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isOver) scheme.error else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            BudgetCardCaption(text = pairLabel)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = CurrencyFormatter.formatCurrency(groupSpending.totalActual, currency),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = " / ",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = CurrencyFormatter.formatCurrency(groupSpending.totalBudget, currency),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}

/** The rounded progress track; [progress] is clamped to 0..1. */
@Composable
fun BudgetProgressTrack(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val barShape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimensions.Component.progressBarHeight)
            .clip(barShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = Dimensions.Alpha.divider)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction = progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(barShape)
                .background(color),
        )
    }
}

/**
 * When the budget's window ends, framed per cadence ("Resets in X days" /
 * "Runs 1 Jun – 30 Jun · N days left" / "Finished"). The overage is not
 * repeated here: the hero figure already says how far over the budget is.
 * The window is the budget's own current window, so the number is the same
 * on every month view.
 */
@Composable
fun budgetRenewalText(groupSpending: BudgetGroupSpending): String {
    val budget = groupSpending.group.budget
    val locale = LocalConfiguration.current.locales[0]
    val dateFormatter = AppDates.dayMonthFormatter()
    return when {
        groupSpending.daysRemaining == 0 && groupSpending.daysElapsed >= groupSpending.windowDays ->
            stringResource(R.string.budgets_finished)
        groupSpending.periodType == BudgetPeriodType.WEEKLY -> {
            val renewalIn = (groupSpending.daysRemaining - 1).coerceAtLeast(0)
            val weekdayName = DayOfWeek.of((budget.weekStartDay ?: 1).coerceIn(1, 7))
                .getDisplayName(TextStyle.FULL, locale)
            if (renewalIn == 0) {
                stringResource(R.string.budgets_resets_today_weekly, weekdayName)
            } else {
                pluralStringResource(R.plurals.budgets_resets_in_weekly, renewalIn, renewalIn, weekdayName)
            }
        }
        groupSpending.periodType == BudgetPeriodType.MONTHLY -> {
            val startDay = budget.monthStartDay ?: groupSpending.windowStart.dayOfMonth
            val renewalIn = (groupSpending.daysRemaining - 1).coerceAtLeast(0)
            if (renewalIn == 0) {
                stringResource(R.string.budgets_resets_today_monthly, startDay)
            } else {
                pluralStringResource(R.plurals.budgets_resets_in_monthly, renewalIn, renewalIn, startDay)
            }
        }
        groupSpending.periodType == BudgetPeriodType.CUSTOM -> {
            val range = stringResource(
                R.string.budgets_date_range,
                groupSpending.windowStart.format(dateFormatter),
                groupSpending.windowEnd.format(dateFormatter),
            )
            if (groupSpending.daysRemaining >= 1) {
                // >1 counts the days after today; ==1 reads as "1 day".
                val left = (groupSpending.daysRemaining - 1).coerceAtLeast(1)
                pluralStringResource(R.plurals.budgets_runs_days_remaining, left, range, left)
            } else {
                stringResource(R.string.budgets_runs_finished, range)
            }
        }
        else -> pluralStringResource(
            R.plurals.budgets_days_remaining,
            groupSpending.daysRemaining,
            groupSpending.daysRemaining,
        )
    }
}

/**
 * The Home carousel's budget card: Cashiro's budget card as a single tap
 * target that opens the Budgets screen. It shows percent used beside the name
 * in place of the overview card's history and overflow actions.
 */
@Composable
fun BudgetCard(
    groupSpending: BudgetGroupSpending,
    currency: String,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    blurEffects: Boolean = false,
    hazeState: HazeState? = null
) {
    val budget = groupSpending.group.budget
    val pctUsed = groupSpending.percentageUsed
    val hasLimit = groupSpending.hasLimit

    // One animated fraction drives both the bar and the % pill, so the pill
    // never reads 80% while the bar is still at 40%.
    var targetFraction by remember { mutableFloatStateOf(0f) }
    val usedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "progressAnimation"
    )
    LaunchedEffect(pctUsed) {
        targetFraction = (pctUsed / 100f).coerceAtMost(1f)
    }
    val barFraction = usedFraction.coerceAtLeast(0f)
    // Settled — or once the bar is full, where counting on to e.g. 244% would just
    // tick next to "over budget" — read pctUsed itself (fraction * 100 can also
    // land on 79.999 → "79%").
    val pillPercent = (if (usedFraction == pctUsed / 100f || (usedFraction >= 1f && pctUsed >= 100f)) pctUsed else usedFraction * 100f).toInt()

    val budgetColor = budget.color.toColorOr(MaterialTheme.colorScheme.primary)
    val statusColor = budgetStatusColor(pctUsed)
    val barColor = budgetBarColor(pctUsed, budgetColor)

    // Home's frosted-glass card, with Cashiro's faint budget-colour border.
    GlassCard(
        modifier = modifier,
        onClick = onClick,
        blurEffects = blurEffects,
        hazeState = hazeState,
        // Cashiro BudgetCard: 1dp border at 10% of the budget colour.
        rimColor = budgetColor.copy(alpha = 0.1f),
        // The wash is painted by the column below so it covers the whole card.
        contentPadding = Dimensions.Padding.none
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .budgetColorWash(budgetColor)
                .padding(horizontal = Spacing.md + Spacing.xs, vertical = Spacing.md)
        ) {
            BudgetCardTitle(
                name = budget.name,
                markerColor = barColor,
                modifier = Modifier.heightIn(min = Dimensions.Icon.large),
            ) {
                if (hasLimit) {
                    Text(
                        text = stringResource(R.string.budget_card_percent, pctUsed.toInt()),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                        modifier = Modifier.padding(start = Spacing.sm)
                    )
                }
            }

            Spacer(modifier = Modifier.height(Spacing.sm))

            if (hasLimit) {
                BudgetHeroFigures(groupSpending = groupSpending, currency = currency)
                Spacer(modifier = Modifier.height(Spacing.md))
                BudgetProgressTrack(progress = barFraction, color = barColor)
                Spacer(modifier = Modifier.height(Spacing.sm))
                Text(
                    text = budgetRenewalText(groupSpending),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                RolloverLine(
                    groupSpending,
                    currency,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
                )
            } else {
                BudgetCardCaption(text = stringResource(R.string.budgets_card_spent_label))
                Text(
                    text = CurrencyFormatter.formatCurrency(groupSpending.totalActual, currency),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Spacing.xs))
                if (groupSpending.limitNeedsRate(currency)) {
                    MissingRateLine()
                } else {
                    Text(
                        text = stringResource(R.string.budget_card_tracking_all),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Small pill that names the budget's cadence: Weekly / Monthly / One-time.
 * Neutral: the word carries the type, and secondary/tertiary aren't statuses.
 */
@Composable
fun CadencePill(periodType: BudgetPeriodType) {
    val label = when (periodType) {
        BudgetPeriodType.WEEKLY -> stringResource(R.string.budget_cadence_weekly)
        BudgetPeriodType.MONTHLY -> stringResource(R.string.budget_cadence_monthly)
        BudgetPeriodType.CUSTOM -> stringResource(R.string.budget_cadence_one_time)
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .background(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = CircleShape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs)
    )
}

private const val BUDGET_WARN_PERCENT = 70
private const val BUDGET_DANGER_PERCENT = 90

/**
 * A budget's status colour at [percent] used — primary, `warning` from 70%, error
 * from 90% — paired with the colour to draw on it, so pill text keeps its contrast.
 * Not `tertiary`: that is a palette accent (pale lilac in Lavender light), not a status.
 */
@Composable
@ReadOnlyComposable
fun budgetStatusColors(percent: Float): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when {
        percent >= BUDGET_DANGER_PERCENT -> error to onError
        percent >= BUDGET_WARN_PERCENT ->
            warning to warning.bestInk()
        else -> primary to onPrimary
    }
}

/** A whisper of the budget's color over the card surface (#763). */
@Composable
fun Color.tintedSurface(): Color =
    copy(alpha = 0.10f).compositeOver(MaterialTheme.colorScheme.surfaceContainerLow)

/** Makes a pace label a 48dp button that toggles [PaceInfo] below it. */
@Composable
internal fun Modifier.paceInfoToggle(onToggle: () -> Unit): Modifier = this
    .defaultMinSize(Dimensions.Component.minTouchTarget, Dimensions.Component.minTouchTarget)
    .clickable(onClickLabel = stringResource(R.string.budget_pace_what_is), role = Role.Button, onClick = onToggle)

/** Inline explanation of pace; a polite live region so TalkBack reads it when it opens. */
@Composable
internal fun PaceInfo(visible: Boolean, text: String) {
    AnimatedVisibility(visible = visible, enter = pwExpand(), exit = pwCollapse()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = Spacing.xs).semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

/**
 * How a rolled-over budget's limit is made up: "Base X + Y carried over = Z", or
 * why nothing carried, or, in the period rollover was turned on in, when it starts.
 * Nothing at all when rollover is off, or carried exactly 0 after its first period.
 * [color]: the "Spent X of Y" line's above it. [onAddRate] opens Exchange Rates, offered when a missing
 * rate stopped the carry.
 */
@Composable
fun RolloverLine(
    groupSpending: BudgetGroupSpending,
    currency: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onAddRate: (() -> Unit)? = null
) {
    val budget = groupSpending.group.budget
    if (!budget.rolloverEnabled) return
    RolloverLine(
        limit = groupSpending.totalBudget,
        carry = groupSpending.carry,
        gap = groupSpending.carryGap,
        currency = currency,
        startsNext = budget.periodType.takeIf {
            BudgetRollover.isFirstPeriod(budget, groupSpending.windowStart, groupSpending.windowEnd)
        },
        modifier = modifier,
        color = color,
        onAddRate = onAddRate
    )
}

/**
 * [RolloverLine] for a [limit] (in [currency]) that already has [carry] in it.
 * [startsNext]: this is rollover's first period, of that cadence.
 */
@Composable
fun RolloverLine(
    limit: BigDecimal,
    carry: BigDecimal,
    gap: CarryGap?,
    currency: String,
    startsNext: BudgetPeriodType? = null,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onAddRate: (() -> Unit)? = null
) {
    val text = when {
        gap != null -> stringResource(gap.message)
        carry.signum() != 0 -> stringResource(
            if (carry.signum() > 0) R.string.budget_rollover_carried_in else R.string.budget_rollover_carried_out,
            CurrencyFormatter.formatCurrency(limit - carry, currency),
            CurrencyFormatter.formatCurrency(carry.abs(), currency),
            CurrencyFormatter.formatCurrency(limit, currency)
        )
        startsNext == BudgetPeriodType.WEEKLY -> stringResource(R.string.budget_rollover_starts_next_week)
        startsNext == BudgetPeriodType.MONTHLY -> stringResource(R.string.budget_rollover_starts_next_month)
        else -> return
    }
    Column(modifier = modifier) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color
        )
        if (gap == CarryGap.NO_RATE && onAddRate != null) {
            TextButton(onClick = onAddRate, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text(stringResource(R.string.budget_rollover_add_rate))
            }
        }
    }
}

/** The budget has a limit, but no exchange rate turns it into [currency], so the card can't show it. */
internal fun BudgetGroupSpending.limitNeedsRate(currency: String): Boolean =
    !hasLimit && group.totalBudgetAmount.signum() > 0 &&
        !currency.equals(group.budget.currency, ignoreCase = true)

/** Says why a budget with a limit shows none ([limitNeedsRate]). [onAddRate] opens Exchange Rates. */
@Composable
fun MissingRateLine(modifier: Modifier = Modifier, onAddRate: (() -> Unit)? = null) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.plan_budget_missing_rate),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.warning
        )
        if (onAddRate != null) {
            TextButton(onClick = onAddRate, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text(stringResource(R.string.budget_rollover_add_rate))
            }
        }
    }
}

/** Why nothing carried over. */
@get:StringRes
internal val CarryGap.message: Int
    get() = when (this) {
        CarryGap.NO_RATE -> R.string.budget_rollover_incomplete
    }
