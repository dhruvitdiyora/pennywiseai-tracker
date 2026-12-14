package com.pennywiseai.tracker.presentation.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.ledger.forTotals
import com.pennywiseai.tracker.ui.theme.*
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.Money
import com.pennywiseai.tracker.utils.sumByCurrency
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** How much of [rows] is in [selected], for a day heading's check mark. */
internal fun pickedState(rows: List<TransactionEntity>, selected: Set<Long>): ToggleableState = when (rows.count { it.id in selected }) {
    0 -> ToggleableState.Off
    rows.size -> ToggleableState.On
    else -> ToggleableState.Indeterminate
}

/**
 * A day's heading in the Transactions list: "Today", "Yesterday" or "Mon, Nov 17"
 * on the left, the day's [net] (money in less spent, per currency, see
 * [daySubtotals]) on the right. Our Cashiro group header: a short accent bar in
 * the primary colour, then the label. The raw figures are formatted here so the
 * hide-amounts switch re-masks them. Painted on the page background so it can
 * stick while its rows scroll under it.
 */
@Composable
internal fun ActivityDayHeader(
    title: String,
    net: List<Money>?,
    modifier: Modifier = Modifier,
    /** While picking rows, how much of the day is picked: a tap picks or clears all of it. */
    selection: ToggleableState? = null,
    onToggle: () -> Unit = {},
) {
    val netText = net?.let { formatDayNet(it) }
    // `background`, not `surface`: an AMOLED-style theme has a true-black page and a
    // tinted surface, which would show as a slab behind the pinned header.
    val pageBg = MaterialTheme.colorScheme.background
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = modifier
            .fillMaxWidth()
            .background(pageBg)
            .then(if (selection != null) Modifier.triStateToggleable(selection, role = Role.Checkbox, onClick = onToggle) else Modifier)
            .padding(start = Spacing.md, end = Spacing.md, top = Spacing.md, bottom = Spacing.sm)
            // One heading node, so TalkBack reads the date and its net together.
            .semantics(mergeDescendants = true) { heading() }
    ) {
        if (selection != null) {
            Icon(
                imageVector = when (selection) {
                    ToggleableState.On -> Icons.Rounded.CheckCircle
                    ToggleableState.Indeterminate -> Icons.Rounded.RemoveCircleOutline
                    ToggleableState.Off -> Icons.Rounded.RadioButtonUnchecked
                },
                contentDescription = null,
                tint = if (selection == ToggleableState.Off) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(Dimensions.Icon.medium),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(
                        width = Dimensions.Component.headerAccentBarWidth,
                        height = Dimensions.Component.headerAccentBarHeight,
                    )
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (netText != null) {
            Text(
                text = netText,
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End
            )
        }
    }
}

/**
 * A day's "In … · Out …" lines, one per currency, shown as a plain list item
 * under its [ActivityDayHeader] rather than inside it: with several currencies
 * at a large font the sticky header would grow tall enough to cover the rows.
 * A balanced day ($100 in, $100 out) has no net but still shows these.
 */
@Composable
internal fun ActivityDayInOut(
    inOut: List<DayInOut>,
    modifier: Modifier = Modifier
) {
    // Hidden, one masked line: a line per currency would still say how many there are.
    val lines = when {
        inOut.isEmpty() -> return
        AmountPrivacy.hidden -> listOf(
            stringResource(R.string.txn_list_day_in_out, AmountPrivacy.MASK, AmountPrivacy.MASK)
        )
        else -> inOut.map { flow ->
            stringResource(
                R.string.txn_list_day_in_out,
                CurrencyFormatter.formatCurrency(flow.moneyIn, flow.currency),
                CurrencyFormatter.formatCurrency(flow.moneyOut, flow.currency)
            )
        }
    }
    // The line's own text sets its direction, so an untranslated "In $100 · Out $40"
    // keeps its order in an RTL UI; the UI's direction only picks the edge it sits on.
    val endEdge = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Left else TextAlign.Right
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md)
            .padding(bottom = Spacing.sm)
            .semantics(mergeDescendants = true) {}
    ) {
        lines.forEach { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall.tabular().copy(textDirection = TextDirection.Content),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = endEdge,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * The day's rows that count, each as the currency it's shown in and its signed
 * amount (money in positive, spent negative): its converted figure in unified
 * mode when there is one, else its own.
 */
private fun dayFlows(
    rows: List<TransactionEntity>,
    splitShares: CategorySplitShares?,
    convertedAmounts: Map<Long, BigDecimal>,
    displayCurrency: String?
): List<Pair<String, BigDecimal>> = rows.mapNotNull { tx ->
    val sign = when (tx.transactionType) {
        TransactionType.INCOME -> BigDecimal.ONE
        TransactionType.EXPENSE -> BigDecimal.ONE.negate()
        // Card spend, like transfers, stays out of Spent / Money in, so out of the net too.
        TransactionType.CREDIT, TransactionType.TRANSFER, TransactionType.INVESTMENT -> return@mapNotNull null
    }
    // As the totals count it: loans, lent shares and excluded rows drop out.
    val counted = (if (splitShares != null) splitShares.forTotals(tx) else tx.forTotals())?.amount
        ?: return@mapNotNull null
    val shown = splitShares?.shownAmount(tx) ?: tx.amount
    val converted = convertedAmounts[tx.id]
    if (converted != null && displayCurrency != null && shown.signum() != 0) {
        val inDisplay = if (counted.compareTo(shown) == 0) converted
        else converted.multiply(counted).divide(shown, 2, RoundingMode.HALF_UP)
        displayCurrency to inDisplay * sign
    } else {
        tx.currency to counted * sign
    }
}

/** What came into and went out of a day in one currency, both positive. */
internal data class DayInOut(
    val currency: String,
    val moneyIn: BigDecimal,
    val moneyOut: BigDecimal
)

/** A day's subtotals as raw figures, for [ActivityDayHeader] and [ActivityDayInOut] to format. */
internal data class DaySubtotals(
    /** Money in less spent per currency, largest first; zero buckets left out. */
    val net: List<Money>,
    /**
     * Money in and spent per currency, only where money went both ways (one
     * way, the net already says it). Busiest currency first.
     */
    val inOut: List<DayInOut>
)

/**
 * The day's net and in/out from one pass over the rows that count (see
 * [dayFlows]). Buckets are never added together, so a mixed day keeps one
 * figure per currency.
 */
internal fun daySubtotals(
    rows: List<TransactionEntity>,
    splitShares: CategorySplitShares?,
    convertedAmounts: Map<Long, BigDecimal>,
    displayCurrency: String?
): DaySubtotals {
    val flows = dayFlows(rows, splitShares, convertedAmounts, displayCurrency)
    val net = flows.sumByCurrency({ it.first }, { it.second }).values
        .filter { it.amount.signum() != 0 }
        .sortedByDescending { it.amount.abs() }
    val moneyIn = flows.filter { it.second.signum() > 0 }.sumByCurrency({ it.first }, { it.second })
    val moneyOut = flows.filter { it.second.signum() < 0 }.sumByCurrency({ it.first }, { it.second.negate() })
    val inOut = moneyIn.mapNotNull { (currency, inMoney) ->
        moneyOut[currency]?.let { outMoney -> DayInOut(currency, inMoney.amount, outMoney.amount) }
    }.sortedByDescending { it.moneyIn + it.moneyOut }
    return DaySubtotals(net, inOut)
}

/**
 * A day's [net] as text, "−₹500 · +$10" for a mixed day, or null when it nets
 * to nothing. Masked while amounts are hidden.
 */
internal fun formatDayNet(net: List<Money>): String? {
    if (net.isEmpty()) return null
    if (AmountPrivacy.hidden) return AmountPrivacy.MASK
    return net.joinToString(" \u00B7 ") { money ->
        CurrencyFormatter.signed(
            if (money.amount.signum() > 0) "+" else "-",
            CurrencyFormatter.formatCurrency(money.amount.abs(), money.currency)
        )
    }
}

/** The list's rows in display order, cut into days when sorted by date. */
internal data class DaySection(
    /** Null when the list is sorted by amount or merchant: one section, no heading. */
    val date: LocalDate?,
    val rows: List<TransactionEntity>
)

internal fun daySections(rows: List<TransactionEntity>, sort: SortOption): List<DaySection> = when {
    rows.isEmpty() -> emptyList()
    sort == SortOption.DATE_NEWEST || sort == SortOption.DATE_OLDEST ->
        // groupBy keeps first-seen order, so the days follow the sort.
        rows.groupBy { it.dateTime.toLocalDate() }.map { (day, dayRows) -> DaySection(day, dayRows) }
    else -> listOf(DaySection(null, rows))
}

/** "Today", "Yesterday", "Mon, Nov 17", with the year when it isn't this one. */
@Composable
internal fun dayTitle(day: LocalDate, today: LocalDate = LocalDate.now()): String = when (day) {
    today -> stringResource(R.string.txn_list_group_today)
    today.minusDays(1) -> stringResource(R.string.txn_list_group_yesterday)
    else -> {
        val date = if (day.year == today.year) AppDates.dayMonthFormatter() else AppDates.dateFormatter()
        AppDates.pattern("EEE").format(day) + ", " + date.format(day)
    }
}
