package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.icons.iconax.Convertshape2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax

@Composable
internal fun DuplicateAccountDialog(
    source: AccountBalanceEntity,
    target: AccountBalanceEntity,
    onMerge: () -> Unit,
    onDismiss: () -> Unit
) {
    PennyWiseConfirmDialog(
        title = stringResource(R.string.duplicate_accounts_title),
        message = stringResource(
            R.string.duplicate_accounts_message,
            AccountBalanceEntity.accountLabel(source.bankName, source.accountLast4),
            AccountBalanceEntity.accountLabel(target.bankName, target.accountLast4)
        ),
        icon = Iconax.Convertshape2,
        confirmLabel = stringResource(R.string.duplicate_accounts_merge),
        onConfirm = onMerge,
        dismissLabel = stringResource(R.string.duplicate_accounts_keep),
        onDismiss = onDismiss,
    )
}
