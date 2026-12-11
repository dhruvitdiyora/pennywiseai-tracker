package com.pennywiseai.tracker.presentation.split

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.domain.loan.SplitRules
import com.pennywiseai.tracker.ui.theme.Spacing

/**
 * One model per bill: split with people (their shares are loans, paid back as loan
 * repayments), reimbursable or with money back linked (#1745, it comes back whole), or paid
 * by somebody else (you owe them your part). A bill is only ever one of them, so the menu
 * says which one is in the way instead of leaving the action out.
 */
enum class BillBlock {
    SPLIT,
    REIMBURSABLE,
    MONEY_BACK,
    PAID_BY_OTHER;

    /** Shown under "Split with…" ([splitBlock] never gives [SPLIT]: a split bill offers "Edit split"). */
    @get:StringRes
    val splitReason: Int
        get() = when (this) {
            SPLIT, REIMBURSABLE -> R.string.bill_block_split_reimbursable
            MONEY_BACK -> R.string.bill_block_split_money_back
            PAID_BY_OTHER -> R.string.bill_block_split_paid_by_other
        }

    /** Shown under "Mark as reimbursable" ([reimburseBlock] never gives [REIMBURSABLE]). */
    @get:StringRes
    val reimburseReason: Int
        get() = when (this) {
            SPLIT -> R.string.bill_block_reimburse_split
            REIMBURSABLE, MONEY_BACK -> R.string.bill_block_reimburse_money_back
            PAID_BY_OTHER -> R.string.bill_block_reimburse_paid_by_other
        }
}

/**
 * Why [txn], a bill that could otherwise be split, can't be now; null when it can be split
 * ([canSplit]) or isn't a bill at all (not offered). [paidByOther]: a bill somebody else paid.
 */
fun splitBlock(txn: TransactionEntity, paidByOther: Boolean): BillBlock? = when {
    !SplitRules.isBill(txn.transactionType) || txn.loanId != null || txn.isDeleted -> null
    paidByOther -> BillBlock.PAID_BY_OTHER
    txn.reimbursementStatus != null -> BillBlock.REIMBURSABLE
    txn.refundedTotal != null -> BillBlock.MONEY_BACK
    else -> null
}

/**
 * Why [txn] can't be marked reimbursable; null when it can be
 * ([com.pennywiseai.tracker.data.database.entity.canMarkReimbursable]) or the action isn't
 * offered (not money out, or reimbursable already).
 */
fun reimburseBlock(txn: TransactionEntity, paidByOther: Boolean): BillBlock? = when {
    txn.isDeleted || txn.reimbursementStatus != null -> null
    txn.transactionType != TransactionType.EXPENSE && txn.transactionType != TransactionType.CREDIT -> null
    paidByOther -> BillBlock.PAID_BY_OTHER
    txn.lentSharesTotal != null -> BillBlock.SPLIT
    txn.refundedTotal != null -> BillBlock.MONEY_BACK
    else -> null
}

/** A menu action that this bill can't take, shown with the reason instead of being left out. */
@Composable
fun BlockedMenuItem(label: String, icon: ImageVector, @StringRes reason: Int) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // The action itself reads as unavailable; the reason under it stays fully readable.
    val dimmed = muted.copy(alpha = 0.6f)
    DropdownMenuItem(
        text = {
            Column(Modifier.padding(vertical = Spacing.xs)) {
                Text(label)
                Text(stringResource(reason), style = MaterialTheme.typography.bodySmall, color = muted)
            }
        },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = {},
        enabled = false,
        colors = MenuDefaults.itemColors(disabledTextColor = dimmed, disabledLeadingIconColor = dimmed),
    )
}
