package com.pennywiseai.tracker.presentation.common

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.pennywiseai.tracker.BuildConfig
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.export.ExportResult
import com.pennywiseai.tracker.ui.components.ConnectedButtonPair
import com.pennywiseai.tracker.ui.components.PennyWiseAlertDialog
import com.pennywiseai.tracker.ui.components.SupportDevelopmentDialog
import com.pennywiseai.tracker.ui.components.SupportNudgeCard
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.icons.iconax.Clock
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.ExportArrow02
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Share
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.utils.AppDates
import kotlinx.coroutines.launch
import java.text.DecimalFormat

@Composable
fun ExportTransactionsDialog(
    transactions: List<TransactionEntity>,
    onDismiss: () -> Unit,
    viewModel: ExportViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var exportState by remember { mutableStateOf<ExportState>(ExportState.Ready) }
    // F-Droid support nudge: a successful export is a natural, capped moment
    // to invite a tip. Never shown on Play builds.
    var showSupportNudge by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    LaunchedEffect(exportState) {
        if (exportState is ExportState.Success &&
            BuildConfig.IS_FDROID_BUILD &&
            viewModel.claimSupportNudge()
        ) {
            showSupportNudge = true
        }
    }

    val startExport: () -> Unit = {
        scope.launch {
            viewModel.exportTransactions(transactions).collect { result ->
                when (result) {
                    is ExportResult.Progress -> {
                        exportState = ExportState.Exporting(
                            progress = result.progress,
                            message = result.message
                        )
                    }
                    is ExportResult.Success -> {
                        exportState = ExportState.Success(
                            uri = result.uri,
                            fileName = result.fileName,
                            transactionCount = result.transactionCount,
                            fileSizeBytes = result.fileSizeBytes
                        )
                    }
                    is ExportResult.Error -> {
                        exportState = ExportState.Error(
                            message = result.message
                        )
                    }
                }
            }
        }
    }

    PennyWiseAlertDialog(
        onDismissRequest = {
            if (exportState !is ExportState.Exporting) {
                onDismiss()
            }
        },
        icon = {
            val icon = when (exportState) {
                is ExportState.Ready -> Iconax.ExportArrow02
                is ExportState.Exporting -> Iconax.Clock
                is ExportState.Success -> Icons.Rounded.CheckCircle
                is ExportState.Error -> Iconax.Danger
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when (exportState) {
                    is ExportState.Success -> MaterialTheme.colorScheme.success
                    is ExportState.Error -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        },
        title = {
            Text(
                text = when (exportState) {
                    is ExportState.Ready -> stringResource(R.string.txn_export_title_ready)
                    is ExportState.Exporting -> stringResource(R.string.txn_export_title_exporting)
                    is ExportState.Success -> stringResource(R.string.txn_export_title_success)
                    is ExportState.Error -> stringResource(R.string.txn_export_title_error)
                },
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                when (val state = exportState) {
                    is ExportState.Ready -> {
                        Text(
                            text = pluralStringResource(R.plurals.txn_export_ready_message, transactions.size, transactions.size),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        GroupedList {
                            val hasRange = transactions.isNotEmpty()
                            GroupedRow(position = if (hasRange) ListItemPosition.Top else ListItemPosition.Single) {
                                RowLabels(title = stringResource(R.string.txn_export_total_transactions))
                                Text(
                                    text = transactions.size.toString(),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (hasRange) {
                                val dateFormatter = AppDates.dateFormatter()
                                val startDate = transactions.last().dateTime.format(dateFormatter)
                                val endDate = transactions.first().dateTime.format(dateFormatter)
                                GroupedRow(position = ListItemPosition.Bottom) {
                                    RowLabels(
                                        title = stringResource(R.string.txn_export_date_range),
                                        subtitle = stringResource(R.string.txn_export_date_range_value, startDate, endDate)
                                    )
                                }
                            }
                        }
                    }

                    is ExportState.Exporting -> {
                        LinearWavyProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is ExportState.Success -> {
                        Text(
                            text = pluralStringResource(R.plurals.txn_export_success_message, state.transactionCount, state.transactionCount),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        GroupedList {
                            GroupedRow(position = ListItemPosition.Single) {
                                IconTile(
                                    icon = Iconax.DocumentText2,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    size = Dimensions.Icon.list,
                                    glyphSize = Dimensions.Icon.inline
                                )
                                RowLabels(
                                    title = state.fileName,
                                    subtitle = stringResource(R.string.txn_export_file_size, formatFileSize(state.fileSizeBytes)),
                                    titleMaxLines = 2
                                )
                            }
                        }

                        // F-Droid-only, frequency-capped tip-jar nudge.
                        if (showSupportNudge) {
                            SupportNudgeCard(onClick = { showSupportDialog = true })
                        }
                    }

                    is ExportState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (val state = exportState) {
                is ExportState.Ready -> ConnectedButtonPair(
                    dismissLabel = stringResource(R.string.txn_export_action_cancel),
                    onDismiss = onDismiss,
                    confirmLabel = stringResource(R.string.txn_export_action_export),
                    onConfirm = startExport
                )

                // No buttons during export
                is ExportState.Exporting -> Unit

                is ExportState.Success -> ConnectedButtonPair(
                    dismissLabel = stringResource(R.string.txn_export_action_done),
                    onDismiss = onDismiss,
                    confirmLabel = stringResource(R.string.txn_export_action_share),
                    onConfirm = {
                        // Share the exported file
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_STREAM, state.uri)
                            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.txn_export_share_subject))
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.txn_export_share_chooser_title)))
                    }
                )

                is ExportState.Error -> ConnectedButtonPair(
                    dismissLabel = stringResource(R.string.txn_export_action_close),
                    onDismiss = onDismiss,
                    confirmLabel = stringResource(R.string.txn_export_action_retry),
                    onConfirm = { exportState = ExportState.Ready }
                )
            }
        }
    )

    if (showSupportDialog) {
        SupportDevelopmentDialog(onDismiss = { showSupportDialog = false })
    }
}

private sealed class ExportState {
    object Ready : ExportState()
    data class Exporting(val progress: Float, val message: String) : ExportState()
    data class Success(
        val uri: android.net.Uri,
        val fileName: String,
        val transactionCount: Int,
        val fileSizeBytes: Long
    ) : ExportState()
    data class Error(val message: String) : ExportState()
}

private fun formatFileSize(bytes: Long): String {
    val df = DecimalFormat("#.##")
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${df.format(bytes / 1024.0)} KB"
        else -> "${df.format(bytes / (1024.0 * 1024.0))} MB"
    }
}
