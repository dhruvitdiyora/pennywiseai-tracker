package com.pennywiseai.tracker.presentation.trash

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.formatAmount
import com.pennywiseai.tracker.domain.usecase.TrashRefusal
import com.pennywiseai.tracker.presentation.transactions.TransactionListColumn
import com.pennywiseai.tracker.presentation.transactions.TransactionSearchBar
import com.pennywiseai.tracker.presentation.transactions.transactionDateHeader
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.SelectionAction
import com.pennywiseai.tracker.ui.components.SelectionActionBar
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.TransactionItem
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.Search
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.icons.iconax.Undo
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AppDates
import java.time.LocalDate

@Composable
fun TrashScreen(onNavigateBack: () -> Unit, viewModel: TrashViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    TrashScreenContent(
        state = state,
        notice = notice,
        onNoticeShown = viewModel::noticeShown,
        onNavigateBack = onNavigateBack,
        onSearch = viewModel::search,
        onToggle = viewModel::toggle,
        onSelectAll = viewModel::selectAll,
        onClearSelection = viewModel::clearSelection,
        onRestore = viewModel::restore,
    )
}

/** The Trash without its view model, for screenshot tests. */
@Composable
fun TrashScreenContent(
    state: TrashUiState,
    notice: TrashNotice?,
    onNoticeShown: () -> Unit,
    onNavigateBack: () -> Unit,
    onSearch: (String) -> Unit,
    onToggle: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onRestore: (List<Long>) -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val view = LocalView.current
    // The rows a confirm dialog is open for (one tapped, or the ones picked).
    var confirming by rememberSaveable { mutableStateOf<List<Long>?>(null) }
    val noticeText = notice?.let { noticeText(it) }
    LaunchedEffect(notice) {
        if (notice != null && noticeText != null) {
            onNoticeShown()
            snackbar.showSnackbar(noticeText, duration = SnackbarDuration.Long)
        }
    }

    PennyWiseScaffold(
        title = stringResource(R.string.trash_title),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.trash_back),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            SelectionActionBar(
                visible = state.selecting,
                actions = listOf(
                    SelectionAction(Iconax.Undo, stringResource(R.string.trash_restore)) { confirming = state.selected.toList() },
                ),
            ) { close ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.trash_select_all)) },
                    leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null) },
                    onClick = { close(); onSelectAll() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.trash_unselect_all)) },
                    leadingIcon = { Icon(Icons.Rounded.Deselect, contentDescription = null) },
                    onClick = { close(); onClearSelection() },
                )
            }
        },
    ) { padding ->
        TransactionListColumn(
            listState = listState,
            bottomPadding = padding.calculateBottomPadding() + Spacing.Layout.scrollBottomPadding,
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
        ) {
            if (state.total > 0 || state.query.isNotEmpty()) {
                item(key = "search") {
                    TransactionSearchBar(
                        query = state.query,
                        onQueryChange = onSearch,
                        placeholder = stringResource(R.string.trash_search_placeholder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "note") { KeepNote() }
            when {
                state.loading -> Unit
                state.rows.isEmpty() && state.query.isNotBlank() -> item(key = "empty") {
                    PennyWiseEmptyState(
                        icon = Iconax.Search,
                        headline = stringResource(R.string.trash_empty_search_title),
                        description = stringResource(R.string.trash_empty_search_body, state.query.trim()),
                    )
                }
                state.rows.isEmpty() -> item(key = "empty") {
                    PennyWiseEmptyState(
                        icon = Iconax.Trash,
                        headline = stringResource(R.string.trash_empty_title),
                        description = stringResource(R.string.trash_empty_body),
                    )
                }
                else -> trashRows(
                    rows = state.rows,
                    selected = state.selected,
                    today = today,
                    listState = listState,
                    onTap = { row ->
                        if (state.selecting) onToggle(row.id) else confirming = listOf(row.id)
                    },
                    onLongPress = { row ->
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onToggle(row.id)
                    },
                    onToggleDay = { ids ->
                        val all = ids.all { it in state.selected }
                        ids.filter { (it in state.selected) == all }.forEach(onToggle)
                    },
                )
            }
        }
    }

    confirming?.let { ids ->
        val one = ids.size == 1
        val row = if (one) state.rows.firstOrNull { it.id == ids[0] } else null
        PennyWiseConfirmDialog(
            title = if (one) stringResource(R.string.trash_restore_title) else stringResource(R.string.trash_restore_many_title, ids.size),
            message = if (one) stringResource(R.string.trash_restore_body) else stringResource(R.string.trash_restore_many_body),
            icon = Iconax.Undo,
            confirmLabel = stringResource(R.string.trash_restore),
            onConfirm = {
                confirming = null
                onRestore(ids)
            },
            dismissLabel = stringResource(R.string.trash_cancel),
            onDismiss = { confirming = null },
            confirmEnabled = !state.busy,
        ) {
            if (row != null) {
                Text(
                    text = row.merchantName + " · " + row.formatAmount(),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

/** Under the search: why the rows stay, and how to bring one back. */
@Composable
private fun KeepNote() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xs),
    ) {
        Icon(
            Iconax.Information,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimensions.Icon.inline),
        )
        Text(
            stringResource(R.string.trash_keep_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The rows under a heading per day they were deleted on (`updatedAt`), latest first. */
private fun LazyListScope.trashRows(
    rows: List<TransactionEntity>,
    selected: Set<Long>,
    today: LocalDate,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onTap: (TransactionEntity) -> Unit,
    onLongPress: (TransactionEntity) -> Unit,
    onToggleDay: (List<Long>) -> Unit,
) {
    val selecting = selected.isNotEmpty()
    rows.groupBy { it.updatedAt.toLocalDate() }.forEach { (day, dayRows) ->
        val ids = dayRows.map { it.id }
        val picked = ids.count { it in selected }
        transactionDateHeader(
            key = "day_$day",
            title = { deletedDayTitle(day, today) },
            net = null,
            listState = listState,
            selection = if (!selecting) null else when (picked) {
                0 -> ToggleableState.Off
                ids.size -> ToggleableState.On
                else -> ToggleableState.Indeterminate
            },
            onToggle = { onToggleDay(ids) },
        )
        itemsIndexed(dayRows, key = { _, row -> row.id }) { index, row ->
            val isSelected = row.id in selected
            TransactionItem(
                transaction = row,
                listItemPosition = ListItemPosition.from(index, dayRows.size),
                onClick = { onTap(row) },
                onLongClick = { onLongPress(row) },
                containerColor = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest else null,
                isSelectionMode = selecting,
                isSelected = isSelected,
            )
        }
    }
}

/** "Deleted today", "Deleted yesterday", "Deleted Mon, 7 Dec" (with the year when it isn't this one). */
@Composable
private fun deletedDayTitle(day: LocalDate, today: LocalDate): String = when (day) {
    today -> stringResource(R.string.trash_day_today)
    today.minusDays(1) -> stringResource(R.string.trash_day_yesterday)
    else -> {
        val date = if (day.year == today.year) AppDates.dayMonthFormatter() else AppDates.dateFormatter()
        stringResource(R.string.trash_day_other, AppDates.pattern("EEE").format(day) + ", " + date.format(day))
    }
}

@Composable
private fun noticeText(notice: TrashNotice): String {
    val resources = LocalContext.current.resources
    val reason = when {
        notice.failed -> stringResource(R.string.trash_refused_failed)
        else -> when (notice.reason) {
            TrashRefusal.ALREADY_IN_LIST -> stringResource(R.string.trash_refused_copy)
            TrashRefusal.LOAN_SETTLED -> stringResource(R.string.trash_refused_loan)
            TrashRefusal.GONE -> stringResource(R.string.trash_refused_gone)
            null -> ""
        }
    }
    return when {
        notice.kept == 0 -> resources.getQuantityString(R.plurals.trash_restored, notice.restored, notice.restored)
        notice.restored == 0 && notice.kept == 1 -> reason
        notice.restored == 0 -> resources.getQuantityString(R.plurals.trash_kept, notice.kept, notice.kept, reason)
        else -> resources.getQuantityString(R.plurals.trash_restored, notice.restored, notice.restored) + " " +
            resources.getQuantityString(R.plurals.trash_kept, notice.kept, notice.kept, reason)
    }
}
