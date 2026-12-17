package com.pennywiseai.tracker.presentation.changehistory

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.sync.ActivityEntry
import com.pennywiseai.tracker.data.sync.ActivityQuery
import com.pennywiseai.tracker.data.sync.UndoOutcome
import com.pennywiseai.tracker.presentation.transactions.TransactionListColumn
import com.pennywiseai.tracker.presentation.transactions.transactionDateHeader
import com.pennywiseai.tracker.ui.components.ExpressiveFilterChip
import com.pennywiseai.tracker.ui.components.NoticeCard
import com.pennywiseai.tracker.ui.components.NoticeTone
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.pennyWiseChipColors
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.Filter
import com.pennywiseai.tracker.ui.icons.iconax.History
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.Mobile
import com.pennywiseai.tracker.ui.icons.iconax.Redo
import com.pennywiseai.tracker.ui.icons.iconax.Sync
import com.pennywiseai.tracker.ui.icons.iconax.Undo
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.expense
import com.pennywiseai.tracker.ui.theme.income
import com.pennywiseai.tracker.ui.theme.loan
import com.pennywiseai.tracker.utils.AppDates
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The website's change history on the phone ("Change history"; Home's heatmap card is "Activity").
 * With [transactionId], one transaction's History.
 */
@Composable
internal fun ChangeHistoryScreen(
    onNavigateBack: () -> Unit,
    onOpenSync: () -> Unit,
    transactionId: Long? = null,
    viewModel: ChangeHistoryViewModel = hiltViewModel(),
) {
    LaunchedEffect(transactionId) { viewModel.start(transactionId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    ChangeHistoryContent(
        state = state,
        notice = notice,
        onNoticeShown = viewModel::noticeShown,
        onNavigateBack = onNavigateBack,
        onOpenSync = onOpenSync,
        onSyncNow = viewModel::syncNow,
        onRetry = viewModel::refresh,
        onLoadMore = viewModel::loadMore,
        onDevice = viewModel::setDevice,
        onKind = viewModel::setKind,
        onHideSms = viewModel::setHideSms,
        onClearFilters = viewModel::clearFilters,
        onUndo = viewModel::undo,
    )
}

/** The page without its view model, for screenshot tests. */
@Composable
internal fun ChangeHistoryContent(
    state: ChangeHistoryUiState,
    notice: UndoNotice?,
    onNoticeShown: () -> Unit,
    onNavigateBack: () -> Unit,
    onOpenSync: () -> Unit,
    onSyncNow: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onDevice: (String?) -> Unit,
    onKind: (String?) -> Unit,
    onHideSms: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    onUndo: (ActivityEntry, redo: Boolean) -> Unit,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val text = remember(context) { ActivityText(context.resources) }
    // The entry an Undo (or Redo) dialog is open for.
    var confirming by remember { mutableStateOf<Pair<ActivityEntry, Boolean>?>(null) }
    val noticeText = notice?.let { undoNoticeText(it) }
    LaunchedEffect(notice) {
        if (notice != null && noticeText != null) {
            onNoticeShown()
            snackbar.showSnackbar(noticeText, duration = SnackbarDuration.Long)
        }
    }

    PennyWiseScaffold(
        title = stringResource(if (state.forTransaction) R.string.history_tx_title else R.string.history_title),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.history_back),
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        TransactionListColumn(
            listState = listState,
            bottomPadding = padding.calculateBottomPadding() + Spacing.Layout.scrollBottomPadding,
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
        ) {
            if (!state.forTransaction) {
                item(key = "subtitle") {
                    Text(
                        stringResource(R.string.history_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Spacing.xs, end = Spacing.xs, bottom = Spacing.sm),
                    )
                }
            }
            when (state.gate) {
                HistoryGate.LOADING -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(Spacing.xl), contentAlignment = Alignment.Center) { LoadingIndicator() }
                }
                HistoryGate.NOT_PAIRED -> item(key = "gate") {
                    NoticeCard(
                        icon = Iconax.Sync,
                        title = stringResource(R.string.history_not_paired_title),
                        body = stringResource(R.string.history_not_paired_body),
                        tone = NoticeTone.Info,
                        actionLabel = stringResource(R.string.history_open_sync),
                        onAction = onOpenSync,
                    )
                }
                HistoryGate.NEVER_SYNCED -> item(key = "gate") {
                    NoticeCard(
                        icon = Iconax.Sync,
                        title = stringResource(R.string.history_never_synced_title),
                        body = stringResource(R.string.history_never_synced_body),
                        tone = NoticeTone.Info,
                        actionLabel = stringResource(R.string.history_sync_now),
                        onAction = onSyncNow,
                    )
                }
                HistoryGate.SIGNED_OUT -> item(key = "gate") {
                    val by = state.replacedBy
                    NoticeCard(
                        icon = if (by == null) Iconax.Danger else Iconax.Mobile,
                        title = if (by == null) {
                            stringResource(R.string.history_signed_out_title)
                        } else if (by.isEmpty()) {
                            stringResource(R.string.web_sync_moved_title_unnamed)
                        } else {
                            stringResource(R.string.web_sync_moved_title, by)
                        },
                        body = stringResource(if (by == null) R.string.history_signed_out_body else R.string.web_sync_moved_body),
                        tone = if (by == null) NoticeTone.Error else NoticeTone.Info,
                        actionLabel = stringResource(if (by == null) R.string.history_open_sync else R.string.web_sync_use_this_phone),
                        onAction = onOpenSync,
                    )
                }
                HistoryGate.OFFLINE -> item(key = "gate") {
                    NoticeCard(
                        icon = Iconax.Danger,
                        title = stringResource(R.string.history_offline_title),
                        body = stringResource(R.string.history_offline_body),
                        tone = NoticeTone.Warning,
                        actionLabel = stringResource(R.string.history_try_again),
                        onAction = onRetry,
                    )
                }
                HistoryGate.OLD_SITE -> item(key = "gate") {
                    NoticeCard(
                        icon = Iconax.Information,
                        title = stringResource(R.string.history_old_site_title),
                        body = stringResource(R.string.history_old_site_body),
                        tone = NoticeTone.Neutral,
                    )
                }
                HistoryGate.ERROR -> item(key = "gate") {
                    NoticeCard(
                        icon = Iconax.Danger,
                        title = stringResource(R.string.history_error_title),
                        body = stringResource(R.string.history_error_body, state.errorCode.orEmpty()),
                        tone = NoticeTone.Error,
                        actionLabel = stringResource(R.string.history_try_again),
                        onAction = onRetry,
                    )
                }
                HistoryGate.TX_NOT_SYNCED -> item(key = "gate") {
                    NoticeCard(
                        icon = Iconax.Information,
                        title = stringResource(R.string.history_tx_not_synced),
                        tone = NoticeTone.Neutral,
                    )
                }
                HistoryGate.READY -> readyContent(
                    state = state,
                    text = text,
                    today = today,
                    zone = zone,
                    listState = listState,
                    onRetry = onRetry,
                    onLoadMore = onLoadMore,
                    onDevice = onDevice,
                    onKind = onKind,
                    onHideSms = onHideSms,
                    onClearFilters = onClearFilters,
                    onUndo = { entry, redo -> confirming = entry to redo },
                )
            }
        }
    }

    confirming?.let { (entry, redo) ->
        val words = text.entry(entry)
        PennyWiseConfirmDialog(
            title = stringResource(if (redo) R.string.history_redo_title else R.string.history_undo_title),
            message = text.undoText(entry, redo) + "\n\n" + stringResource(R.string.history_sync_note),
            icon = if (redo) Iconax.Redo else Iconax.Undo,
            confirmLabel = stringResource(if (redo) R.string.history_redo else R.string.history_undo),
            onConfirm = {
                confirming = null
                onUndo(entry, redo)
            },
            dismissLabel = stringResource(R.string.history_cancel),
            onDismiss = { confirming = null },
            confirmEnabled = state.canUndo,
        ) {
            val what = listOfNotNull(words.subject.ifEmpty { null }, words.amount).joinToString(" · ")
            if (what.isNotEmpty()) Text(what, style = MaterialTheme.typography.titleSmall)
        }
    }
}

private fun LazyListScope.readyContent(
    state: ChangeHistoryUiState,
    text: ActivityText,
    today: LocalDate,
    zone: ZoneId,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onDevice: (String?) -> Unit,
    onKind: (String?) -> Unit,
    onHideSms: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    onUndo: (ActivityEntry, Boolean) -> Unit,
) {
    if (!state.forTransaction) {
        item(key = "filters") { Filters(state, onDevice, onKind, onHideSms) }
    }
    if (state.offline) {
        item(key = "offline") {
            // When the list shown last loaded, not when the website stopped answering.
            val time = state.loadedAt?.let { Instant.ofEpochMilli(it).atZone(zone).format(TIME) }.orEmpty()
            NoticeCard(
                icon = Iconax.Danger,
                title = stringResource(R.string.history_offline_kept, time),
                tone = NoticeTone.Warning,
                actionLabel = stringResource(R.string.history_try_again),
                onAction = onRetry,
            )
        }
    }
    if (state.pending > 0) {
        item(key = "pending") {
            NoticeCard(
                icon = Iconax.Sync,
                title = pluralStringResource(R.plurals.history_pending, state.pending, state.pending),
                tone = NoticeTone.Info,
            )
        }
    }
    if (state.entries.isEmpty()) {
        item(key = "empty") {
            when {
                state.forTransaction -> PennyWiseEmptyState(
                    icon = Iconax.History,
                    headline = stringResource(R.string.history_tx_empty_title),
                    description = stringResource(R.string.history_tx_empty_body),
                )
                state.filters.any -> PennyWiseEmptyState(
                    icon = Iconax.Filter,
                    headline = stringResource(R.string.history_empty_filtered_title),
                    description = "",
                    actionLabel = stringResource(R.string.history_show_everything),
                    onAction = onClearFilters,
                )
                else -> PennyWiseEmptyState(
                    icon = Iconax.History,
                    headline = stringResource(R.string.history_empty_title),
                    description = stringResource(R.string.history_empty_body),
                )
            }
        }
        return
    }
    // The site's reason for a view-only entry, once each: not under every entry it applies to.
    val reasonShownOn = mutableMapOf<String, Long>()
    state.entries.forEach { e ->
        val reason = e.reason?.takeIf { it.isNotBlank() && e.undo == "none" && e.kind != "bulk" && e.undoOf == null }
        if (reason != null && reason !in reasonShownOn) reasonShownOn[reason] = e.id
    }
    val reasonFor = reasonShownOn.entries.associate { (reason, id) -> id to reason }
    state.entries.groupBy { localTime(it, zone)?.toLocalDate() ?: today }.forEach { (day, entries) ->
        transactionDateHeader(
            key = "day_$day",
            title = { dayTitle(day, today) },
            net = null,
            listState = listState,
        )
        itemsIndexed(entries, key = { _, e -> e.id }) { index, e ->
            EntryRow(
                entry = e,
                words = text.entry(e),
                time = localTime(e, zone)?.format(TIME).orEmpty(),
                thisPhone = e.deviceId != null && e.deviceId == state.thisDeviceId,
                reason = reasonFor[e.id],
                position = ListItemPosition.from(index, entries.size),
                canUndo = state.canUndo,
                busy = state.busyId == e.id,
                onUndo = onUndo,
            )
        }
    }
    if (state.hasMore) {
        item(key = "more") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (state.loadingMore) {
                    LoadingIndicator(modifier = Modifier.size(Dimensions.Component.minTouchTarget))
                } else {
                    FilledTonalButton(onClick = onLoadMore, enabled = !state.offline, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.history_load_more))
                    }
                }
            }
        }
    }
    if (!state.forTransaction) {
        item(key = "footer") {
            Text(
                stringResource(R.string.history_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.sm),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(
    state: ChangeHistoryUiState,
    onDevice: (String?) -> Unit,
    onKind: (String?) -> Unit,
    onHideSms: (Boolean) -> Unit,
) {
    var deviceOpen by remember { mutableStateOf(false) }
    var kindOpen by remember { mutableStateOf(false) }
    val f = state.filters
    val deviceName: @Composable (DeviceChip) -> String = { d ->
        val name = d.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.history_by_phone)
        if (d.id == state.thisDeviceId) stringResource(R.string.history_this_phone, name) else name
    }
    val kinds = listOf(
        null to R.string.history_filter_all_kinds,
        "add" to R.string.history_filter_added,
        "change" to R.string.history_filter_changed,
        "delete" to R.string.history_filter_deleted,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Box {
            val label = when (val id = f.device) {
                null -> stringResource(R.string.history_filter_all_devices)
                ActivityQuery.WEB -> stringResource(R.string.history_filter_website)
                else -> state.devices.firstOrNull { it.id == id }?.let { deviceName(it) } ?: stringResource(R.string.history_by_phone)
            }
            ExpressiveFilterChip(selected = f.device != null, text = label, icon = Iconax.Mobile, onClick = { deviceOpen = true })
            PennyWiseDropdownMenu(expanded = deviceOpen, onDismissRequest = { deviceOpen = false }) {
                MenuChoice(stringResource(R.string.history_filter_all_devices), f.device == null) { deviceOpen = false; onDevice(null) }
                MenuChoice(stringResource(R.string.history_filter_website), f.device == ActivityQuery.WEB) { deviceOpen = false; onDevice(ActivityQuery.WEB) }
                state.devices.forEach { d ->
                    MenuChoice(deviceName(d), f.device == d.id) { deviceOpen = false; onDevice(d.id) }
                }
            }
        }
        Box {
            val label = stringResource(kinds.first { it.first == f.kind }.second)
            ExpressiveFilterChip(selected = f.kind != null, text = label, icon = Iconax.Filter, onClick = { kindOpen = true })
            PennyWiseDropdownMenu(expanded = kindOpen, onDismissRequest = { kindOpen = false }) {
                kinds.forEach { (kind, res) ->
                    MenuChoice(stringResource(res), f.kind == kind) { kindOpen = false; onKind(kind) }
                }
            }
        }
        FilterChip(
            selected = f.hideSms,
            onClick = { onHideSms(!f.hideSms) },
            label = { Text(stringResource(R.string.history_filter_hide_sms)) },
            leadingIcon = if (f.hideSms) {
                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small)) }
            } else {
                null
            },
            colors = pennyWiseChipColors(),
            shape = MaterialTheme.shapes.extraLarge,
        )
    }
}

@Composable
private fun MenuChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = if (selected) {
            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small)) }
        } else {
            null
        },
        onClick = onClick,
    )
}

/** One action: a coloured dot, what happened and to what, who and when, the amount, and Undo or Redo. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EntryRow(
    entry: ActivityEntry,
    words: EntryText,
    time: String,
    thisPhone: Boolean,
    reason: String?,
    position: ListItemPosition,
    canUndo: Boolean,
    busy: Boolean,
    onUndo: (ActivityEntry, Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dotColor: Color = when (words.dot) {
        EntryDot.ADD -> scheme.income
        EntryDot.CHANGE -> scheme.loan
        EntryDot.DELETE -> scheme.expense
        EntryDot.BULK -> scheme.outline
    }
    // Undo on what can be undone, Redo on what was undone; nothing on a view-only entry.
    val action = when (entry.undo) {
        "available" -> false
        "undone" -> true
        else -> null
    }
    GroupedRow(position = position, verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 6.dp).size(10.dp).background(dotColor, CircleShape))
        // One column: the amount sits on the first line and Undo on the last, so an entry with Undo
        // is never taller than its text.
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val title: @Composable (Modifier) -> Unit = { modifier ->
                Text(
                    words.title,
                    style = MaterialTheme.typography.bodyMedium,
                    textDecoration = if (entry.undone) TextDecoration.LineThrough else null,
                    color = if (entry.undone) scheme.onSurfaceVariant else scheme.onSurface,
                    modifier = modifier,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
                if (words.subject.isNotEmpty()) {
                    Text(words.subject, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
                } else {
                    title(Modifier.weight(1f))
                }
                words.amount?.let { Text(it, style = MaterialTheme.typography.titleSmall, maxLines = 1) }
            }
            if (words.subject.isNotEmpty()) title(Modifier)
            words.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
            val by = if (thisPhone) stringResource(R.string.history_this_phone, words.by) else words.by
            val meta = if (entry.undone) {
                stringResource(R.string.history_by_line, stringResource(R.string.history_undone), stringResource(R.string.history_by_line, by, time))
            } else {
                stringResource(R.string.history_by_line, by, time)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(meta, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (action != null) UndoButton(redo = action, enabled = canUndo, busy = busy, onClick = { onUndo(entry, action) })
            }
            reason?.let {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.Top) {
                    Icon(Iconax.Information, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(Dimensions.Icon.small))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * Undo or Redo at the end of an entry's last line: drawn [UNDO_HEIGHT] tall so the line keeps its
 * height. Its touch area still reaches 48dp: Compose widens a small target into the row's padding.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UndoButton(redo: Boolean, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    if (busy) {
        LoadingIndicator(modifier = Modifier.size(UNDO_HEIGHT))
        return
    }
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        TextButton(
            onClick = onClick,
            enabled = enabled,
            shapes = ButtonDefaults.shapes(),
            contentPadding = PaddingValues(horizontal = Spacing.sm),
            modifier = Modifier.height(UNDO_HEIGHT),
        ) {
            Icon(if (redo) Iconax.Redo else Iconax.Undo, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.inline))
            Spacer(Modifier.width(Spacing.xs))
            Text(stringResource(if (redo) R.string.history_redo else R.string.history_undo))
        }
    }
}

private val UNDO_HEIGHT = 32.dp

@Composable
private fun undoNoticeText(n: UndoNotice): String = when (val o = n.outcome) {
    is UndoOutcome.Done -> when {
        !o.pulled -> stringResource(R.string.history_done_later)
        n.redo -> stringResource(R.string.history_redo_done)
        else -> stringResource(R.string.history_undo_done)
    }
    is UndoOutcome.Refused -> o.reason ?: stringResource(R.string.history_undo_refused)
    UndoOutcome.Waiting -> stringResource(R.string.history_undo_waiting)
    UndoOutcome.Offline -> stringResource(R.string.history_undo_offline)
    UndoOutcome.Unknown -> stringResource(if (n.redo) R.string.history_redo_unknown else R.string.history_undo_unknown)
    UndoOutcome.Gone -> stringResource(R.string.history_undo_gone)
    is UndoOutcome.Unavailable -> stringResource(R.string.history_signed_out_title)
    is UndoOutcome.Failed -> stringResource(R.string.history_undo_failed, o.code)
}

@Composable
private fun dayTitle(day: LocalDate, today: LocalDate): String = when (day) {
    today -> stringResource(R.string.history_day_today)
    today.minusDays(1) -> stringResource(R.string.history_day_yesterday)
    else -> {
        val date = if (day.year == today.year) AppDates.dayMonthFormatter() else AppDates.dateFormatter()
        AppDates.pattern("EEE").format(day) + ", " + date.format(day)
    }
}

private fun localTime(e: ActivityEntry, zone: ZoneId): ZonedDateTime? = runCatching { Instant.parse(e.at).atZone(zone) }.getOrNull()

private val TIME: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
