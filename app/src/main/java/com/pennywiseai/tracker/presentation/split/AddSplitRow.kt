package com.pennywiseai.tracker.presentation.split

import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Profile2User
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.time.LocalDateTime

/** How the Add screen saves a split transaction. */
class AddSplit(
    /** What the transaction is saved as. */
    val amount: BigDecimal,
    /** False when somebody else paid: no account of yours moved. */
    val keepAccount: Boolean,
    /** Attaches the split to the saved transaction. Never throws. */
    val apply: suspend (transactionId: Long) -> Unit,
)

/** The draft as the Add screen saves it, or null when nothing is split. */
@Composable
fun rememberAddSplit(viewModel: SplitBillViewModel, total: BigDecimal?, currency: String): AddSplit? {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val context = LocalContext.current.applicationContext
    val d = draft ?: return null
    if (total == null || !d.fits(total, currency)) return null
    return remember(d, total, currency) {
        AddSplit(d.amountToSave(total, currency), keepAccount = d.form.payer == null) { id ->
            if (!viewModel.applyDraft(d, id, total, currency)) Toast.makeText(context, R.string.add_split_failed, Toast.LENGTH_LONG).show()
        }
    }
}

/** True when a split was chosen that no longer adds up for [total]; Save waits. */
@Composable
fun addSplitBlocks(viewModel: SplitBillViewModel, total: BigDecimal?, currency: String): Boolean {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    return draft?.let { total == null || !it.fits(total, currency) } ?: false
}

/**
 * "Split" on the Add screen, for an expense or a card purchase ([type]). Opens the split sheet.
 * Only an expense can be one somebody else paid: a card purchase is on your own card.
 */
@Composable
fun AddSplitRow(viewModel: SplitBillViewModel, total: BigDecimal?, currency: String, type: TransactionType = TransactionType.EXPENSE) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    LaunchedEffect(type) { if (type != TransactionType.EXPENSE) viewModel.dropDraftPayer() }
    val pending = remember(total, currency, type) {
        total?.let {
            TransactionEntity(
                amount = it,
                merchantName = "",
                category = "",
                transactionType = type,
                dateTime = LocalDateTime.now(),
                transactionHash = "",
                currency = currency,
            )
        }
    }
    LaunchedEffect(pending) { viewModel.setTransaction(pending) }
    val d = draft
    GroupedRow(position = ListItemPosition.Single, onClick = { if (pending != null) viewModel.openSheet() }) {
        Icon(Iconax.Profile2User, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        RowLabels(
                title = stringResource(R.string.add_split_title),
                subtitle = when {
                    d == null -> stringResource(R.string.add_split_none)
                    total == null || !d.fits(total, currency) -> stringResource(R.string.add_split_invalid)
                    else -> stringResource(
                        R.string.add_split_summary,
                        CurrencyFormatter.formatCurrency(d.yourPart(total, currency), currency),
                        CurrencyFormatter.formatCurrency(total, currency),
                    )
                },
            )
        if (d != null) {
            IconButton(onClick = viewModel::clearDraft) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.split_remove))
            }
        }
    }
    pending?.let { SplitBillSheet(viewModel, it) }
}
