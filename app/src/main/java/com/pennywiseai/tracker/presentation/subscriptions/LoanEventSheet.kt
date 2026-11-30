package com.pennywiseai.tracker.presentation.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.LoanEventEffect
import com.pennywiseai.tracker.data.database.entity.LoanEventEntity
import com.pennywiseai.tracker.data.database.entity.LoanEventType
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.domain.spending.EmiPlan
import com.pennywiseai.tracker.domain.spending.EmiSchedule
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.pennyWiseOnSelectedTileColor
import com.pennywiseai.tracker.ui.components.pennyWiseSelectedTileColor
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset

/** What the user wants to do to a fixed-term plan from its EMI sheet. */
enum class LoanEventAction { PREPAY, RATE_CHANGE, FORECLOSE, REBASE, WHAT_IF }

/**
 * Records one loan event on a plan, previewing its effect on the schedule
 * before saving; [LoanEventAction.WHAT_IF] only simulates. All money is in the
 * plan's currency.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanEventSheet(
    subscription: SubscriptionEntity,
    plan: EmiPlan,
    events: List<LoanEventEntity>,
    action: LoanEventAction,
    onDismiss: () -> Unit,
    onSave: (LoanEventEntity) -> Unit,
) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val currency = plan.currency
    fun money(amount: BigDecimal) = CurrencyFormatter.formatCurrency(amount, currency)

    var date by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var amountText by remember {
        mutableStateOf(if (action == LoanEventAction.FORECLOSE) plan.outstandingPrincipal.toPlainString() else "")
    }
    var rateText by remember { mutableStateOf("") }
    var newEmiText by remember { mutableStateOf("") }
    var lumpText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var effect by remember {
        mutableStateOf(
            if (action == LoanEventAction.RATE_CHANGE) LoanEventEffect.KEEP_EMI_EXTEND_TENURE else LoanEventEffect.REDUCE_TENURE,
        )
    }
    val amount = amountText.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    val rate = rateText.toBigDecimalOrNull()?.takeIf { it.signum() >= 0 && it <= BigDecimal(100) }
    val newEmi = newEmiText.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }

    fun candidate(chosen: LoanEventEffect? = effect): LoanEventEntity? {
        val type = when (action) {
            LoanEventAction.PREPAY -> LoanEventType.PREPAYMENT
            LoanEventAction.RATE_CHANGE -> LoanEventType.RATE_CHANGE
            LoanEventAction.FORECLOSE -> LoanEventType.FORECLOSURE
            LoanEventAction.REBASE -> LoanEventType.STATEMENT_REBASE
            LoanEventAction.WHAT_IF -> return null
        }
        when (action) {
            LoanEventAction.PREPAY, LoanEventAction.REBASE -> if (amount == null) return null
            LoanEventAction.RATE_CHANGE -> if (rate == null || (chosen == LoanEventEffect.BOTH && newEmi == null)) return null
            else -> Unit
        }
        return LoanEventEntity(
            uid = "preview",
            subscriptionId = subscription.id,
            date = date,
            type = type,
            amount = if (action == LoanEventAction.RATE_CHANGE) null else amount,
            newRate = if (action == LoanEventAction.RATE_CHANGE) rate else null,
            effect = if (action == LoanEventAction.PREPAY || action == LoanEventAction.RATE_CHANGE) chosen else null,
            newEmi = if (chosen == LoanEventEffect.BOTH) newEmi else null,
            note = note.trim().ifEmpty { null },
        )
    }

    fun previewOf(event: LoanEventEntity?): EmiPlan? = event?.let { EmiSchedule.of(subscription, events + it) }

    val eyebrow = stringResource(
        when (action) {
            LoanEventAction.PREPAY -> R.string.emi_event_eyebrow_prepay
            LoanEventAction.RATE_CHANGE -> R.string.emi_event_eyebrow_rate
            LoanEventAction.FORECLOSE -> R.string.emi_event_eyebrow_foreclose
            LoanEventAction.REBASE -> R.string.emi_event_eyebrow_rebase
            LoanEventAction.WHAT_IF -> R.string.emi_event_eyebrow_what_if
        },
    )

    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets.systemBars },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            EyebrowChip(text = eyebrow, isAccent = false)
            Text(
                // Without the emoji prefix, as the Subscriptions row shows it (213).
                text = subscription.merchantName.withoutLeadingSymbols(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            if (action != LoanEventAction.WHAT_IF) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.emi_event_date, date.format(AppDates.dateFormatter())),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showDatePicker = true }, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.emi_event_change_date))
                    }
                }
            }

            when (action) {
                LoanEventAction.PREPAY -> {
                    MoneyField(amountText, { amountText = it }, stringResource(R.string.emi_event_amount))
                    if (amount != null) {
                        Text(
                            text = stringResource(R.string.emi_prepay_compare_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            listOf(LoanEventEffect.REDUCE_EMI, LoanEventEffect.REDUCE_TENURE).forEach { option ->
                                val preview = remember(amount, date, option, events) { previewOf(candidate(option)) }
                                OptionCard(
                                    title = stringResource(
                                        if (option == LoanEventEffect.REDUCE_EMI) R.string.emi_option_reduce_emi else R.string.emi_option_reduce_tenure,
                                    ),
                                    selected = effect == option,
                                    onClick = { effect = option },
                                    lines = preview?.let { outcomeLines(plan, it, ::money) }.orEmpty(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                LoanEventAction.RATE_CHANGE -> {
                    DecimalField(rateText, { rateText = it.take(6) }, stringResource(R.string.emi_event_new_rate))
                    Text(
                        text = stringResource(R.string.emi_rate_effect_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(
                        LoanEventEffect.KEEP_EMI_EXTEND_TENURE to R.string.emi_rate_option_keep,
                        LoanEventEffect.RAISE_EMI to R.string.emi_rate_option_raise,
                        LoanEventEffect.BOTH to R.string.emi_rate_option_both,
                    ).forEach { (option, label) ->
                        OptionCard(
                            title = stringResource(label),
                            selected = effect == option,
                            onClick = { effect = option },
                            lines = emptyList(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (effect == LoanEventEffect.BOTH) {
                        MoneyField(newEmiText, { newEmiText = it }, stringResource(R.string.emi_event_new_emi))
                    }
                    val preview = remember(rate, newEmi, date, effect, events) { previewOf(candidate()) }
                    if (preview != null) {
                        PreviewCard(outcomeLines(plan, preview, ::money))
                        val applied = preview.events.firstOrNull { it.event.uid == "preview" }
                        if (applied?.negativeAmortisation == true) {
                            Warning(
                                stringResource(
                                    R.string.emi_rate_warning_negative,
                                    money(if (effect == LoanEventEffect.BOTH) newEmi ?: plan.currentEmi ?: subscription.amount else plan.currentEmi ?: subscription.amount),
                                ),
                            )
                        }
                        val longer = preview.regularPayments - plan.regularPayments
                        if (longer > 0) Warning(pluralStringResource(R.plurals.emi_rate_warning_longer, longer, longer))
                    }
                }

                LoanEventAction.FORECLOSE -> {
                    MoneyField(amountText, { amountText = it }, stringResource(R.string.emi_event_amount))
                    Hint(stringResource(R.string.emi_foreclose_hint))
                    val preview = remember(amountText, date, events) { previewOf(candidate()) }
                    val closing = preview?.instalments?.lastOrNull()?.takeIf { it.isForeclosure }
                    if (closing != null && closing.interest.signum() > 0) {
                        Hint(stringResource(R.string.emi_foreclose_charges, money(closing.interest)))
                    }
                }

                LoanEventAction.REBASE -> {
                    MoneyField(amountText, { amountText = it }, stringResource(R.string.emi_event_amount))
                    Hint(stringResource(R.string.emi_rebase_hint))
                    if (amount != null) {
                        val scheduled = scheduledOwedOn(plan, date)
                        val diff = amount.subtract(scheduled)
                        Hint(
                            when (diff.signum()) {
                                1 -> stringResource(R.string.emi_rebase_more, money(diff))
                                -1 -> stringResource(R.string.emi_rebase_less, money(diff.negate()))
                                else -> stringResource(R.string.emi_rebase_same)
                            },
                        )
                        val preview = remember(amount, date, events) { previewOf(candidate()) }
                        preview?.let { PreviewCard(outcomeLines(plan, it, ::money)) }
                    }
                }

                LoanEventAction.WHAT_IF -> {
                    MoneyField(amountText, { amountText = it }, stringResource(R.string.emi_whatif_extra))
                    MoneyField(lumpText, { lumpText = it }, stringResource(R.string.emi_whatif_lump))
                    Hint(stringResource(R.string.emi_whatif_hint))
                    val extra = amount ?: BigDecimal.ZERO
                    val lump = lumpText.toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: BigDecimal.ZERO
                    val results = remember(extra, lump, events) { EmiSchedule.whatIf(subscription, events, extra, lump, null) }
                    if (results != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            results.forEach { result ->
                                OptionCard(
                                    title = stringResource(
                                        if (result.effect == LoanEventEffect.REDUCE_EMI) R.string.emi_option_reduce_emi else R.string.emi_option_reduce_tenure,
                                    ),
                                    selected = false,
                                    onClick = null,
                                    lines = listOfNotNull(
                                        stringResource(R.string.emi_option_emi, money(result.emi)),
                                        pluralStringResource(R.plurals.emi_option_payments_left, result.remainingPayments, result.remainingPayments),
                                        result.paymentsSaved.takeIf { it > 0 }?.let {
                                            pluralStringResource(R.plurals.emi_whatif_fewer, it, it)
                                        },
                                        result.payoffDate?.let { stringResource(R.string.emi_option_ends, it.format(AppDates.dateFormatter())) },
                                        interestLine(result.interestSaved, ::money),
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            if (action != LoanEventAction.WHAT_IF) {
                TonalTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = stringResource(R.string.emi_event_note),
                )
                val event = candidate()
                Button(
                    colors = pennyWiseWideButtonColors(),
                    onClick = {
                        if (event != null) {
                            onSave(event.copy(uid = java.util.UUID.randomUUID().toString()))
                            scope.launch {
                                sheetState.hide()
                                onDismiss()
                            }
                        }
                    },
                    enabled = event != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Dimensions.Component.buttonHeight),
                    shape = RoundedCornerShape(Dimensions.CornerRadius.large),
                    contentPadding = PaddingValues(horizontal = Spacing.md),
                ) {
                    Text(
                        text = stringResource(R.string.emi_event_save),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(Spacing.sm))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        date = java.time.Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.subscriptions_action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.subscriptions_action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

/** The principal the schedule says is owed on [date]: the balance the next instalment after it starts from. */
private fun scheduledOwedOn(plan: EmiPlan, date: LocalDate): BigDecimal {
    val next = plan.instalments.firstOrNull { it.dueDate?.isAfter(date) == true }
        ?: return if (plan.instalments.any { it.dueDate != null }) BigDecimal.ZERO else plan.outstandingPrincipal
    return next.outstandingAfter.add(next.principal)
}

/** New EMI, instalments left, end date and interest change of [preview] against [current]. */
@Composable
private fun outcomeLines(current: EmiPlan, preview: EmiPlan, money: (BigDecimal) -> String): List<String> {
    val left = preview.instalments.count { !it.isPaid }
    return listOfNotNull(
        preview.currentEmi?.takeIf { !preview.isForeclosed }?.let { stringResource(R.string.emi_option_emi, money(it)) },
        pluralStringResource(R.plurals.emi_option_payments_left, left, left),
        preview.payoffDate?.let { stringResource(R.string.emi_option_ends, it.format(AppDates.dateFormatter())) },
        interestLine(current.totalInterest.subtract(preview.totalInterest), money),
    )
}

@Composable
private fun interestLine(saved: BigDecimal, money: (BigDecimal) -> String): String? = when (saved.signum()) {
    1 -> stringResource(R.string.emi_option_interest_saved, money(saved))
    -1 -> stringResource(R.string.emi_option_interest_added, money(saved.negate()))
    else -> null
}

@Composable
private fun OptionCard(
    title: String,
    selected: Boolean,
    onClick: (() -> Unit)?,
    lines: List<String>,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(Dimensions.CornerRadius.card),
        tint = if (selected) pennyWiseSelectedTileColor() else MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onClick,
        contentPadding = Dimensions.Padding.cardCompact,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        // On the selected card's tonal tint, onSurfaceVariant is pale-on-pale in
        // dark theme; follow the container's own colour.
        val lineColor = if (selected) pennyWiseOnSelectedTileColor() else MaterialTheme.colorScheme.onSurfaceVariant
        lines.forEach { line ->
            Text(text = line, style = MaterialTheme.typography.bodySmall, color = lineColor)
        }
    }
}

@Composable
private fun PreviewCard(lines: List<String>) {
    OptionCard(title = lines.firstOrNull().orEmpty(), selected = false, onClick = null, lines = lines.drop(1), modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Warning(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun Hint(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun MoneyField(value: String, onChange: (String) -> Unit, label: String) =
    DecimalField(value, onChange, label)

@Composable
private fun DecimalField(value: String, onChange: (String) -> Unit, label: String) {
    TonalTextField(
        value = value,
        onValueChange = { v ->
            val f = v.filter { c -> c.isDigit() || c == '.' }
            if (f.count { it == '.' } <= 1) onChange(f)
        },
        label = label,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}
