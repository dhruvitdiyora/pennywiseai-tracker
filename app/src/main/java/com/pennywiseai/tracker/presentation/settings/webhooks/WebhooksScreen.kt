package com.pennywiseai.tracker.presentation.settings.webhooks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.*
import com.pennywiseai.tracker.data.webhook.WebhookHeader
import com.pennywiseai.tracker.data.webhook.WebhookSyncReason
import com.pennywiseai.tracker.presentation.settings.GlassGroupedColumn
import com.pennywiseai.tracker.presentation.settings.GlassGroupedRow
import com.pennywiseai.tracker.presentation.settings.GlassPreferenceSwitch
import com.pennywiseai.tracker.ui.components.NoticeCard
import com.pennywiseai.tracker.ui.components.NoticeTone
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.pennyWiseChipColors
import com.pennywiseai.tracker.ui.components.pennyWiseSwitchColors
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.components.tonalTextFieldColors
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.Clock
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.History
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.Link
import com.pennywiseai.tracker.ui.icons.iconax.Send
import com.pennywiseai.tracker.ui.icons.iconax.Sync
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.blue_dark
import com.pennywiseai.tracker.ui.theme.blue_light
import com.pennywiseai.tracker.ui.theme.green_dark
import com.pennywiseai.tracker.ui.theme.green_light
import com.pennywiseai.tracker.ui.theme.indigo_dark
import com.pennywiseai.tracker.ui.theme.indigo_light
import com.pennywiseai.tracker.ui.theme.red_dark
import com.pennywiseai.tracker.ui.theme.red_light
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.utils.AppDates

@Composable
fun WebhooksScreen(onNavigateBack: () -> Unit, viewModel: WebhooksViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = remember(state.editor != null, state.editor?.id, state.historyId) { LazyListState() }
    var deleteProfile by remember { mutableStateOf<WebhookProfileEntity?>(null) }
    val back: () -> Unit = {
        when {
            state.editor != null -> viewModel.closeEditor()
            state.historyId != null -> viewModel.closeHistory()
            else -> onNavigateBack()
        }
    }
    BackHandler(state.editor != null || state.historyId != null, onBack = back)
    val title = when {
        state.editor != null -> stringResource(if (state.editor?.id == null) R.string.webhooks_title_add else R.string.webhooks_title_edit)
        state.historyId != null -> stringResource(R.string.webhooks_title_history)
        else -> stringResource(R.string.webhooks_title)
    }
    PennyWiseScaffold(
        revealAmountsAction = false, // shows no amounts
        title = title,
        onNavigateBack = back,
        backContentDescription = stringResource(R.string.webhooks_back),
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.smd),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.content,
                end = Dimensions.Padding.content,
                top = padding.calculateTopPadding() + Spacing.md,
                bottom = padding.calculateBottomPadding() + Spacing.Layout.scrollBottomPadding
            )
        ) {
            if (state.editor == null) {
                state.message?.let { message ->
                    item { NoticeCard(icon = Iconax.Information, title = message.asString()) }
                }
            }
            when {
                state.editor != null -> {
                    item { WebhookEditor(state.editor!!, state.intervalHours, viewModel::updateEditor) }
                    state.message?.let { message ->
                        item { NoticeCard(icon = Iconax.Danger, title = message.asString(), tone = NoticeTone.Error) }
                    }
                    item {
                        Button(
                            colors = pennyWiseWideButtonColors(),
                            onClick = viewModel::save,
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth(),
                            shapes = ButtonDefaults.shapes()
                        ) {
                            Text(stringResource(R.string.webhooks_editor_save))
                        }
                    }
                }
                state.historyId != null -> {
                    item {
                        SectionHeaderV2(
                            title = state.profiles.firstOrNull { it.id == state.historyId }?.name.orEmpty(),
                            topSpacing = Spacing.none
                        )
                    }
                    if (state.logs.isEmpty()) {
                        item { QuietRow(Iconax.History, stringResource(R.string.webhooks_history_empty)) }
                    }
                    itemsIndexed(state.logs, key = { _, log -> log.id }) { index, log ->
                        val ok = log.status == WebhookLogStatus.SUCCESS
                        GlassGroupedRow(
                            position = ListItemPosition.from(index, state.logs.size),
                            modifier = Modifier.animateItem(),
                            verticalAlignment = Alignment.Top
                        ) {
                            IconTile(
                                icon = if (ok) Icons.Rounded.Check else Iconax.Danger,
                                containerColor = if (ok) green_light else red_light,
                                contentColor = if (ok) green_dark else red_dark
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                Text(
                                    stringResource(if (ok) R.string.webhooks_history_delivered else R.string.webhooks_history_failed),
                                    color = if (ok) MaterialTheme.colorScheme.success else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(log.message, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    stringResource(
                                        R.string.webhooks_log_meta,
                                        log.syncReason.label(),
                                        AppDates.dateFormatter().format(log.createdAt),
                                        log.createdAt.toLocalTime().withNano(0).toString()
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (log.batchCount > 1) {
                                    Text(
                                        pluralStringResource(R.plurals.webhooks_history_batches, log.batchCount, log.batchCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    item {
                        Text(
                            stringResource(R.string.webhooks_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    item {
                        Button(colors = pennyWiseWideButtonColors(), onClick = viewModel::newProfile, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.inline))
                            Spacer(Modifier.width(Spacing.sm))
                            Text(stringResource(R.string.webhooks_add))
                        }
                    }
                    item {
                        GlassGroupedColumn(position = ListItemPosition.Single) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                                IconTile(Iconax.Clock, blue_light, blue_dark)
                                TextField(
                                    state.interval, viewModel::setInterval, Modifier.weight(1f),
                                    label = { Text(stringResource(R.string.webhooks_interval_label)) }, singleLine = true,
                                    supportingText = { Text(stringResource(R.string.webhooks_interval_hint)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = MaterialTheme.shapes.large,
                                    colors = tonalTextFieldColors(MaterialTheme.colorScheme.surfaceContainerHigh)
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                FilledTonalButton(onClick = viewModel::saveInterval, enabled = !state.busy, shapes = ButtonDefaults.shapes()) {
                                    Text(stringResource(R.string.webhooks_interval_apply))
                                }
                                OutlinedButton(
                                    onClick = { viewModel.syncNow() },
                                    enabled = !state.busy && state.profiles.any { it.enabled },
                                    shapes = ButtonDefaults.shapes()
                                ) {
                                    Icon(Iconax.Sync, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.inline))
                                    Spacer(Modifier.width(Spacing.sm))
                                    Text(stringResource(R.string.webhooks_sync_all_now))
                                }
                            }
                        }
                    }
                    if (state.profiles.isEmpty()) {
                        item { QuietRow(Iconax.Link, stringResource(R.string.webhooks_empty)) }
                    }
                    items(state.profiles, key = { it.id }) { profile ->
                        WebhookProfileCard(profile, !state.busy, Modifier.animateItem(),
                            onEdit = { viewModel.edit(profile) },
                            onEnabled = { viewModel.setEnabled(profile.id, it) },
                            onTest = { viewModel.sendTest(profile.id) },
                            onSync = { viewModel.syncNow(profile.id) },
                            onHistory = { viewModel.showHistory(profile.id) },
                            onDelete = { deleteProfile = profile })
                    }
                }
            }
        }
    }
    deleteProfile?.let { profile ->
        PennyWiseConfirmDialog(
            title = stringResource(R.string.webhooks_delete_title),
            message = stringResource(R.string.webhooks_delete_body, profile.name),
            confirmLabel = stringResource(R.string.webhooks_delete_confirm),
            onConfirm = { viewModel.delete(profile.id); deleteProfile = null },
            dismissLabel = stringResource(R.string.webhooks_delete_cancel),
            onDismiss = { deleteProfile = null },
            icon = Iconax.Trash,
            destructive = true
        )
    }
}

/** A one-line glass row for an empty list: quiet icon, quiet text. */
@Composable
private fun QuietRow(icon: ImageVector, text: String) {
    GlassGroupedRow(position = ListItemPosition.Single) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimensions.Icon.medium)
        )
        RowLabels(title = text)
    }
}

@Composable
private fun WebhookProfileCard(
    profile: WebhookProfileEntity, enabled: Boolean, modifier: Modifier, onEdit: () -> Unit,
    onEnabled: (Boolean) -> Unit, onTest: () -> Unit, onSync: () -> Unit,
    onHistory: () -> Unit, onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    GlassGroupedColumn(position = ListItemPosition.Single, modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            IconTile(Iconax.Link, indigo_light, indigo_dark)
            Column(Modifier.weight(1f)) {
                Text(
                    profile.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    runCatching { java.net.URI(profile.url).host }.getOrNull().orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${profile.currency} · ${profile.rangePreset.label()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(profile.enabled, onEnabled, enabled = enabled, colors = pennyWiseSwitchColors())
        }
        Text(
            stringResource(if (profile.enabled) R.string.webhooks_auto_sync_on else R.string.webhooks_auto_sync_off),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        profile.lastError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        profile.lastSyncedAt?.let {
            Text(
                stringResource(R.string.webhooks_last_sync, AppDates.dateTimeFormatter().format(it)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        // One visible action keeps the row from overflowing in long locales;
        // the rest sit in the overflow menu.
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = onEdit, enabled = enabled, shapes = ButtonDefaults.shapes()) {
                Icon(Iconax.Edit2, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.inline))
                Spacer(Modifier.width(Spacing.sm))
                Text(stringResource(R.string.webhooks_action_edit))
            }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.MoreVert, stringResource(R.string.transactions_more_options))
                }
                PennyWiseDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.webhooks_action_test)) },
                        leadingIcon = { Icon(Iconax.Send, contentDescription = null) },
                        enabled = enabled,
                        onClick = { menu = false; onTest() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.webhooks_action_sync)) },
                        leadingIcon = { Icon(Iconax.Sync, contentDescription = null) },
                        enabled = enabled && profile.enabled,
                        onClick = { menu = false; onSync() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.webhooks_action_history)) },
                        leadingIcon = { Icon(Iconax.History, contentDescription = null) },
                        onClick = { menu = false; onHistory() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.webhooks_delete_confirm)) },
                        leadingIcon = { Icon(Iconax.Trash, contentDescription = null) },
                        enabled = enabled,
                        colors = MenuDefaults.itemColors(
                            textColor = MaterialTheme.colorScheme.error,
                            leadingIconColor = MaterialTheme.colorScheme.error
                        ),
                        onClick = { menu = false; onDelete() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WebhookEditor(editor: WebhookEditorState, interval: Int, update: ((WebhookEditorState) -> WebhookEditorState) -> Unit) {
    var rangeMenu by remember { mutableStateOf(false) }
    val fieldColors = tonalTextFieldColors(MaterialTheme.colorScheme.surfaceContainerHigh)
    val fieldShape = MaterialTheme.shapes.large
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
        // ── Name and address ──
        GlassGroupedColumn(position = ListItemPosition.Top) {
            TextField(editor.name, { value -> update { it.copy(name = value) } }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.webhooks_editor_name)) }, singleLine = true,
                shape = fieldShape, colors = fieldColors)
            TextField(editor.url, { value -> update { it.copy(url = value) } }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.webhooks_editor_url)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = fieldShape, colors = fieldColors)
            if (editor.url.trim().startsWith("http://", true)) {
                Text(
                    stringResource(R.string.webhooks_editor_http_warning),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            TextField(editor.currency, { value -> update { it.copy(currency = value.uppercase()) } }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.webhooks_editor_currency)) }, singleLine = true,
                shape = fieldShape, colors = fieldColors)
        }
        // ── Schedule ──
        GlassPreferenceSwitch(
            title = stringResource(R.string.webhooks_editor_enable_auto),
            subtitle = if (editor.enabled) pluralStringResource(R.plurals.webhooks_editor_auto_on_warning, interval, interval)
            else stringResource(R.string.webhooks_editor_auto_off_warning),
            checked = editor.enabled,
            onCheckedChange = { value -> update { it.copy(enabled = value) } },
            position = ListItemPosition.Middle,
            leadingIcon = { IconTile(Iconax.Clock, blue_light, blue_dark) }
        )
        // ── Data and range ──
        GlassGroupedColumn(position = ListItemPosition.Middle) {
            Text(stringResource(R.string.webhooks_editor_data_section), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                WebhookDataType.entries.forEach { type ->
                    FilterChip(type in editor.types, onClick = { update {
                        it.copy(types = if (type in it.types) it.types - type else it.types + type)
                    } }, label = { Text(type.label()) }, shapes = FilterChipDefaults.shapes(),
                        colors = pennyWiseChipColors())
                }
            }
            Box {
                OutlinedButton(onClick = { rangeMenu = true }, shapes = ButtonDefaults.shapes()) {
                    Icon(Iconax.Calendar, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.inline))
                    Spacer(Modifier.width(Spacing.sm))
                    Text(stringResource(R.string.webhooks_range, editor.range.label()))
                }
                PennyWiseDropdownMenu(rangeMenu, onDismissRequest = { rangeMenu = false }) {
                    WebhookRangePreset.entries.forEach { range ->
                        DropdownMenuItem(
                            text = { Text(range.label()) },
                            trailingIcon = if (range == editor.range) {
                                { Icon(Icons.Rounded.Check, contentDescription = null) }
                            } else null,
                            onClick = {
                                update { it.copy(range = range) }; rangeMenu = false
                            }
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.webhooks_editor_range_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (editor.range == WebhookRangePreset.CUSTOM) {
                TextField(editor.start, { value -> update { it.copy(start = value) } }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.webhooks_editor_start_date)) }, singleLine = true,
                    shape = fieldShape, colors = fieldColors)
                TextField(editor.end, { value -> update { it.copy(end = value) } }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.webhooks_editor_end_date)) }, singleLine = true,
                    shape = fieldShape, colors = fieldColors)
            }
        }
        // ── Headers ──
        GlassGroupedColumn(position = ListItemPosition.Bottom) {
            Text(stringResource(R.string.webhooks_editor_headers_section), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.webhooks_editor_headers_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            editor.headers.forEachIndexed { index, header ->
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    TextField(header.key, { value -> update { it.copy(headers = it.headers.toMutableList().apply {
                        this[index] = this[index].copy(key = value)
                    }) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.webhooks_editor_header_name)) }, singleLine = true,
                        shape = fieldShape, colors = fieldColors)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextField(header.value, { value -> update { it.copy(headers = it.headers.toMutableList().apply {
                            this[index] = this[index].copy(value = value)
                        }) } }, Modifier.weight(1f), label = { Text(stringResource(R.string.webhooks_editor_header_value)) }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = fieldShape, colors = fieldColors)
                        IconButton(onClick = { update { it.copy(headers = it.headers.filterIndexed { i, _ -> i != index }) } }, shapes = IconButtonDefaults.shapes()) {
                            Icon(Iconax.Trash, stringResource(R.string.webhooks_editor_remove_header), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            OutlinedButton(onClick = { update { it.copy(headers = it.headers + WebhookHeader("", "")) } }, shapes = ButtonDefaults.shapes()) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.inline))
                Spacer(Modifier.width(Spacing.sm))
                Text(stringResource(R.string.webhooks_editor_add_header))
            }
        }
    }
}

@Composable
private fun WebhookRangePreset.label(): String = stringResource(when (this) {
    WebhookRangePreset.SINCE_LAST_SUCCESS -> R.string.webhooks_range_since_last_success
    WebhookRangePreset.TODAY -> R.string.webhooks_range_today
    WebhookRangePreset.CURRENT_WEEK -> R.string.webhooks_range_current_week
    WebhookRangePreset.CURRENT_MONTH -> R.string.webhooks_range_current_month
    WebhookRangePreset.PREVIOUS_MONTH -> R.string.webhooks_range_previous_month
    WebhookRangePreset.LAST_30_DAYS -> R.string.webhooks_range_last_30_days
    WebhookRangePreset.CUSTOM -> R.string.webhooks_range_custom
})

@Composable
private fun WebhookDataType.label(): String = stringResource(when (this) {
    WebhookDataType.SUMMARY -> R.string.webhooks_data_summary
    WebhookDataType.TRANSACTIONS -> R.string.webhooks_data_transactions
    WebhookDataType.BUDGETS -> R.string.webhooks_data_budgets
    WebhookDataType.ACCOUNTS -> R.string.webhooks_data_accounts
    WebhookDataType.SUBSCRIPTIONS -> R.string.webhooks_data_subscriptions
})

@Composable
private fun WebhookSyncReason.label(): String = stringResource(when (this) {
    WebhookSyncReason.MANUAL -> R.string.webhooks_reason_manual
    WebhookSyncReason.INTERVAL -> R.string.webhooks_reason_interval
    WebhookSyncReason.SCHEDULED -> R.string.webhooks_reason_scheduled
    WebhookSyncReason.TEST -> R.string.webhooks_reason_test
})
