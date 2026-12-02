package com.pennywiseai.tracker.presentation.split

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.utils.CurrencyFormatter

/** "Paid by" on the transaction screen, for your part of a bill somebody else paid. */
@Composable
fun BorrowedBillSection(
    viewModel: SplitBillViewModel,
    transaction: TransactionEntity,
    onOpenLoan: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val borrowed by viewModel.borrowed.collectAsStateWithLifecycle()
    val (bill, payer) = borrowed ?: return
    if (bill.transactionId != transaction.id) return
    val currency = transaction.currency
    GroupedList(modifier) {
        GroupedRow(position = ListItemPosition.Single, onClick = { onOpenLoan(bill.loanId) }) {
            RowLabels(
                title = stringResource(R.string.borrowed_paid_by, payer),
                subtitle = stringResource(
                    R.string.borrowed_of_total,
                    CurrencyFormatter.formatCurrency(bill.amount, currency),
                    CurrencyFormatter.formatCurrency(bill.billTotal, currency),
                ),
            )
        }
    }
    Row(modifier) {
        // The expense was edited since: the debt follows only when asked.
        if (bill.amount.compareTo(transaction.amount) != 0) {
            TextButton(onClick = viewModel::syncBorrowed) {
                Text(stringResource(R.string.borrowed_update, CurrencyFormatter.formatCurrency(transaction.amount, currency)))
            }
        }
        TextButton(onClick = viewModel::removeBorrowed) {
            Text(stringResource(R.string.borrowed_remove), color = MaterialTheme.colorScheme.error)
        }
    }
}
