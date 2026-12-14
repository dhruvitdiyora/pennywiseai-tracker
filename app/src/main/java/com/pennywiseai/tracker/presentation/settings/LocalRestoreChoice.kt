package com.pennywiseai.tracker.presentation.settings

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.backup.ImportStrategy
import com.pennywiseai.tracker.presentation.settings.cloud.ConfirmDialog
import com.pennywiseai.tracker.presentation.settings.cloud.RestoreChoiceDialog
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Trash

/** A backup file was picked while the app has transactions: replace them, or merge. */
@Composable
internal fun LocalRestoreChoice(onChoose: (ImportStrategy) -> Unit, onDismiss: () -> Unit) {
    var confirmReplace by rememberSaveable { mutableStateOf(false) }
    if (confirmReplace) {
        ConfirmDialog(
            title = stringResource(R.string.cloud_backup_replace_confirm_title),
            body = stringResource(R.string.restore_replace_confirm_body),
            confirm = stringResource(R.string.cloud_backup_replace_confirm_action),
            destructive = true,
            icon = { Icon(Iconax.Trash, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            onConfirm = { onChoose(ImportStrategy.REPLACE_ALL) },
            onDismiss = { confirmReplace = false },
        )
    } else {
        RestoreChoiceDialog(
            title = stringResource(R.string.restore_choice_title),
            body = stringResource(R.string.restore_choice_body),
            mergeBody = stringResource(R.string.restore_choice_merge_body),
            replaceBody = stringResource(R.string.restore_choice_replace_body),
            onMerge = { onChoose(ImportStrategy.MERGE) },
            onReplace = { confirmReplace = true },
            onDismiss = onDismiss,
        )
    }
}
