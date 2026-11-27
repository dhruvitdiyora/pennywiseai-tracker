package com.pennywiseai.tracker.presentation.transactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.BudgetImpactType
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.presentation.split.canSplit
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.icons.iconax.Graph
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Split
import com.pennywiseai.tracker.ui.icons.iconax.Transfer
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing

/** The "this isn't plain spending" answers that apply to [txn] (#1050). */
enum class WhatWasThis { LOAN, SPLIT, SAVING, REFUND, OWN_TRANSFER }

fun whatWasThisOptions(txn: TransactionEntity, hasLoan: Boolean): List<WhatWasThis> = buildList {
    // Already on a loan or split (a split bill is on Loans, one share per person):
    // answered, and the editor won't let its type change anyway. A paired transfer
    // leg is answered too: it's one side of a move between the user's own accounts.
    if (hasLoan || txn.loanId != null || txn.lentSharesTotal != null || txn.transferPairId != null) return@buildList
    add(WhatWasThis.LOAN)
    if (canSplit(txn)) add(WhatWasThis.SPLIT)
    if (txn.transactionType == TransactionType.EXPENSE) add(WhatWasThis.SAVING)
    if (txn.transactionType == TransactionType.INCOME && txn.budgetImpactType != BudgetImpactType.DEDUCT_SPENT) {
        add(WhatWasThis.REFUND)
    }
    if (txn.transactionType == TransactionType.EXPENSE || txn.transactionType == TransactionType.INCOME) {
        add(WhatWasThis.OWN_TRANSFER)
    }
}

@Composable
internal fun WhatWasThisRow(onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.HelpOutline,
                contentDescription = null,
                modifier = Modifier.size(Dimensions.Icon.medium),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.what_was_this_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.what_was_this_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhatWasThisSheet(
    options: List<WhatWasThis>,
    onDismiss: () -> Unit,
    onPick: (WhatWasThis) -> Unit
) {
    PennyWiseBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text(
                stringResource(R.string.what_was_this_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(vertical = Spacing.sm)
            )
            GroupedList {
                options.forEachIndexed { index, option ->
                    val (icon, title, hint) = option.labels()
                    GroupedRow(
                        position = ListItemPosition.from(index, options.size),
                        onClick = { onPick(option) }
                    ) {
                        IconTile(
                            icon = icon,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            size = Dimensions.Icon.list,
                            glyphSize = Dimensions.Icon.inline
                        )
                        RowLabels(title = stringResource(title), subtitle = stringResource(hint))
                    }
                }
            }
        }
    }
}

private fun WhatWasThis.labels(): Triple<ImageVector, Int, Int> = when (this) {
    WhatWasThis.LOAN -> Triple(Icons.Rounded.Handshake, R.string.what_was_this_loan, R.string.what_was_this_loan_hint)
    WhatWasThis.SPLIT -> Triple(Iconax.Split, R.string.what_was_this_split, R.string.what_was_this_split_hint)
    WhatWasThis.SAVING -> Triple(Iconax.Graph, R.string.what_was_this_saving, R.string.what_was_this_saving_hint)
    WhatWasThis.REFUND -> Triple(Icons.AutoMirrored.Rounded.Undo, R.string.what_was_this_refund, R.string.what_was_this_refund_hint)
    WhatWasThis.OWN_TRANSFER -> Triple(Iconax.Transfer, R.string.what_was_this_transfer, R.string.what_was_this_transfer_hint)
}
