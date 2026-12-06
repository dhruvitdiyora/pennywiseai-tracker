package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.foundation.layout.Box
import com.pennywiseai.tracker.ui.components.tonalTextFieldColors
import com.pennywiseai.tracker.ui.components.cards.toShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.TextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import com.pennywiseai.tracker.ui.text.withCommittedText
import com.pennywiseai.tracker.ui.components.FormSheetButtons
import com.pennywiseai.tracker.ui.components.PennyWiseFormSheet
import com.pennywiseai.tracker.ui.components.orSupporting
import com.pennywiseai.tracker.ui.components.rememberAmountEntry
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.domain.spending.CardBillStatus
import com.pennywiseai.tracker.presentation.loans.LoanSheetTitle
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.ConnectedButtonPair
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.cards.BudgetProgressTrack
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.SHORT_DATE
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.debt
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/**
 * A credit card's "Bill" card: a receipt tile, what's left to pay and when, and
 * how much of the statement is paid as a track. Without a bill it says what to
 * add so Safe to spend can set it aside. The pencil edits the due day and
 * statement amount; the footer opens the card's bills by statement.
 */
@Composable
fun CardBillCard(
    status: CardBillStatus,
    onSave: (dueDay: Int?, amount: BigDecimal?) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the card's bills by statement; the link is hidden when null. */
    onOpenBills: (() -> Unit)? = null,
    /** What the last statement still asks for, worked out from tracked rows (formatted); null if unknown. */
    workedOutBill: String? = null,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val card = status.card
    val bill = status.bill
    val today = LocalDate.now()
    val scheme = MaterialTheme.colorScheme
    val overdue = bill?.isOverdue(today) == true
    val entered = card.cardBillAmount != null && card.cardDueDay != null

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        onClick = { editing = true },
        contentPadding = Spacing.md,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.smd)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(
                    icon = if (overdue) Iconax.Danger else Iconax.Receipt1,
                    containerColor = if (overdue) scheme.errorContainer else scheme.surfaceContainerHighest,
                    contentColor = if (overdue) scheme.error else scheme.onSurfaceVariant,
                    size = Dimensions.Icon.list,
                    glyphSize = Dimensions.Icon.inline,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Text(
                        text = stringResource(R.string.card_bill_title),
                        style = PennyWiseText.rowTitle,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = when {
                            bill == null && entered && status.needsBill -> stringResource(R.string.card_bill_new_statement)
                            bill == null && entered -> stringResource(R.string.card_bill_paid)
                            bill == null && workedOutBill != null -> stringResource(R.string.card_bill_confirm_worked_out, workedOutBill)
                            bill == null -> stringResource(R.string.card_bill_add)
                            overdue -> stringResource(
                                R.string.card_bill_overdue,
                                CurrencyFormatter.formatCurrency(bill.remaining, bill.currency),
                                bill.dueDate.format(SHORT_DATE)
                            )
                            else -> stringResource(
                                R.string.card_bill_due,
                                CurrencyFormatter.formatCurrency(bill.remaining, bill.currency),
                                bill.dueDate.format(SHORT_DATE)
                            )
                        },
                        style = PennyWiseText.rowSubtitle,
                        color = if (overdue) scheme.error else scheme.onSurfaceVariant,
                        // Shown in full: capped at three lines it stopped mid-sentence
                        // with no ellipsis (209). It is at most a few short lines.
                    )
                }
                IconButton(onClick = { editing = true }) {
                    Icon(
                        imageVector = Iconax.Edit2,
                        contentDescription = stringResource(R.string.card_bill_edit),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(Dimensions.Icon.inline),
                    )
                }
            }

            if (bill != null && bill.amount.signum() > 0) {
                // Paid of billed, as a track: green once it's all paid.
                val progress = bill.paid.divide(bill.amount, 4, RoundingMode.HALF_UP).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    AmountText(
                        text = stringResource(
                            R.string.card_bills_paid_of,
                            CurrencyFormatter.formatCurrency(bill.paid, bill.currency),
                            CurrencyFormatter.formatCurrency(bill.amount, bill.currency)
                        ),
                        style = PennyWiseText.amountSmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    BudgetProgressTrack(
                        progress = progress,
                        color = when {
                            bill.isRetired -> scheme.success
                            overdue -> scheme.error
                            // Paying back what's owed: the debt role, as on every other
                            // repayment track (`primary` was a black bar in light).
                            else -> scheme.debt
                        },
                    )
                }
            }
            if (bill != null && status.needsBill) {
                Text(
                    text = stringResource(R.string.card_bill_new_statement),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (onOpenBills != null) {
                TextButton(
                    onClick = onOpenBills,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(R.string.card_bills_open))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.small),
                    )
                }
            }
        }
    }

    if (editing) {
        CardBillSheet(
            dueDay = card.cardDueDay,
            // A paid or older bill's amount isn't offered: saved unchanged, it would
            // quietly become the new statement's. Left blank, that bill stays as it was.
            amount = card.cardBillAmount.takeUnless { status.awaitsNewStatement },
            forNewStatement = status.awaitsNewStatement,
            currency = card.currency,
            onDismiss = { editing = false },
            onSave = { day, amount ->
                onSave(day, amount)
                editing = false
            },
            onClear = {
                onClear()
                editing = false
            }
        )
    }
}

/** The card bill editor: due day and statement amount as tonal fields, Cancel / Save below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardBillSheet(
    dueDay: Int?,
    amount: BigDecimal?,
    forNewStatement: Boolean,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (Int?, BigDecimal?) -> Unit,
    onClear: () -> Unit
) {
    // No day until the user types one: a made-up due day could mark the bill overdue.
    // Saveable, like the open editor itself: a rotation keeps the draft (upstream).
    var dayText by rememberSaveable { mutableStateOf(dueDay?.toString().orEmpty()) }
    val day = dayText.trim().toIntOrNull()?.takeIf { it in 1..31 }
    val dayValid = dayText.isBlank() || day != null
    var text by rememberSaveable { mutableStateOf(amount?.toPlainString().orEmpty()) }
    val parsed = text.trim().toBigDecimalOrNull()
    val valid = text.isBlank() || (parsed != null && parsed.signum() >= 0)
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    if (confirmClear) {
        // Clearing drops the bill from Safe to spend, so ask first. Cancel returns
        // to the editor with what was typed still there.
        PennyWiseConfirmDialog(
            title = stringResource(R.string.card_bill_clear_title),
            message = stringResource(R.string.card_bill_clear_message),
            confirmLabel = stringResource(R.string.manage_accounts_action_clear),
            onConfirm = onClear,
            dismissLabel = stringResource(R.string.accounts_action_cancel),
            onDismiss = { confirmClear = false },
            icon = Iconax.Trash,
            destructive = true,
        )
        return
    }

    // Sums typed into the amount ("1200+340"), with the operator row above the keyboard.
    val amountEntry = rememberAmountEntry(text, { text = it }, currency)
    val amountSum = amountEntry.sumHint
    // A sum that can't be an amount ("5÷0") isn't a blank one: Save would clear the bill.
    val amountValid = valid && amountSum?.isError != true

    // Upstream's form sheet on our chrome: the title on top, Cancel / Save pinned under the form.
    PennyWiseFormSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.card_bill_title),
        actions = {
            FormSheetButtons(
                dismissText = stringResource(R.string.accounts_action_cancel),
                confirmText = stringResource(R.string.accounts_action_save),
                // Read the fields now, not as last drawn: a Save in the same frame as an edit gets the edit.
                onConfirm = withCommittedText {
                    onSave(dayText.trim().toIntOrNull()?.takeIf { it in 1..31 }, text.trim().toBigDecimalOrNull())
                },
                confirmEnabled = amountValid && dayValid && !amountEntry.isUnfinished,
            )
            if (dueDay != null || amount != null) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(
                        onClick = { confirmClear = true },
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.manage_accounts_action_clear))
                    }
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
            TonalTextField(
                value = dayText,
                onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) dayText = it },
                label = stringResource(R.string.card_bill_due_day_label),
                position = ListItemPosition.Top,
                supportingText = stringResource(
                    when {
                        !dayValid -> R.string.card_bill_due_day_error
                        // Empty is a real state: no due day, so nothing is set aside yet.
                        dayText.isBlank() -> R.string.card_bill_due_day_not_set
                        else -> R.string.card_bill_due_day_description
                    }
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = !dayValid,
            )
            TextField(
                state = amountEntry.state,
                inputTransformation = amountEntry.inputTransformation,
                label = { Text(stringResource(R.string.card_bill_amount_label, currency), fontWeight = FontWeight.SemiBold) },
                supportingText = amountSum.orSupporting {
                    Text(
                        stringResource(
                            if (forNewStatement) R.string.card_bill_amount_new_hint else R.string.card_bill_amount_hint
                        )
                    )
                },
                isError = !amountValid,
                textStyle = PennyWiseText.amountRow,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = ListItemPosition.Bottom.toShape(),
                colors = tonalTextFieldColors(),
                modifier = Modifier.fillMaxWidth().then(amountEntry.modifier),
            )
        }
    }
}
