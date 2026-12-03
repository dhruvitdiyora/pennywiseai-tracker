package com.pennywiseai.tracker.presentation.settings.aiaccess

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.aiaccess.AiRelayClient
import com.pennywiseai.tracker.presentation.settings.GlassGroupedColumn
import com.pennywiseai.tracker.presentation.settings.GlassGroupedRow
import com.pennywiseai.tracker.presentation.settings.GlassPreferenceSwitch
import com.pennywiseai.tracker.ui.components.NoticeCard
import com.pennywiseai.tracker.ui.components.NoticeTone
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.tonalTextFieldColors
import com.pennywiseai.tracker.ui.icons.iconax.Chart2
import com.pennywiseai.tracker.ui.icons.iconax.Copy
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.Link
import com.pennywiseai.tracker.ui.icons.iconax.Magicpen
import com.pennywiseai.tracker.ui.icons.iconax.Padlock
import com.pennywiseai.tracker.ui.icons.iconax.SecuritySafe
import com.pennywiseai.tracker.ui.icons.iconax.Setting2
import com.pennywiseai.tracker.ui.icons.iconax.Share
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.amber_dark
import com.pennywiseai.tracker.ui.theme.amber_light
import com.pennywiseai.tracker.ui.theme.blue_dark
import com.pennywiseai.tracker.ui.theme.blue_light
import com.pennywiseai.tracker.ui.theme.grey_dark
import com.pennywiseai.tracker.ui.theme.grey_light
import com.pennywiseai.tracker.ui.theme.indigo_dark
import com.pennywiseai.tracker.ui.theme.indigo_light
import com.pennywiseai.tracker.ui.theme.purple_dark
import com.pennywiseai.tracker.ui.theme.purple_light
import com.pennywiseai.tracker.ui.theme.teal_dark
import com.pennywiseai.tracker.ui.theme.teal_light
import com.pennywiseai.tracker.utils.AppDates
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

@Composable
fun AiAccessScreen(onNavigateBack: () -> Unit, viewModel: AiAccessViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val relayUrl by viewModel.relayUrl.collectAsStateWithLifecycle()
    val allowChanges by viewModel.allowChanges.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }
    var showRelay by rememberSaveable { mutableStateOf(relayUrl != AiRelayClient.DEFAULT_RELAY_URL) }
    var relayInput by rememberSaveable(relayUrl) { mutableStateOf(relayUrl) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1_000) } }
    // Messages are momentary: clear them so a passing network blip doesn't stay on screen.
    LaunchedEffect(state.message) { if (state.message != null) { delay(6_000); viewModel.clearMessage() } }
    val clipboard = LocalClipboardManager.current
    val connectorUrl = AiRelayClient.connectorUrl(relayUrl)
    val dashboardUrl = AiRelayClient.dashboardUrl(relayUrl)
    fun mmss(seconds: Long) = (seconds / 60).toInt() to (seconds % 60).toInt()

    PennyWiseScaffold(
        revealAmountsAction = false, // shows no amounts
        title = stringResource(R.string.ai_access_title),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.ai_access_back),
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.smd),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.content,
                end = Dimensions.Padding.content,
                top = padding.calculateTopPadding() + Spacing.md,
                bottom = padding.calculateBottomPadding() + Spacing.Layout.scrollBottomPadding
            )
        ) {
            item {
                Text(
                    stringResource(R.string.ai_access_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // The relay-address error shows under its field instead.
            state.message?.takeIf { it != R.string.ai_access_relay_invalid }?.let { message ->
                item {
                    NoticeCard(
                        icon = if (state.messageIsError) Iconax.Danger else Iconax.Information,
                        title = stringResource(message),
                        tone = if (state.messageIsError) NoticeTone.Error else NoticeTone.Info
                    )
                }
            }

            // ── AI session ──
            item {
                GlassGroupedColumn(position = ListItemPosition.Single) {
                    BlockHeader(Iconax.Magicpen, purple_light, purple_dark, stringResource(R.string.ai_access_session_title))
                    val s = session
                    if (s == null) {
                        Text(
                            stringResource(R.string.ai_access_session_off),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            listOf(15, 30, 60).forEach { m ->
                                val label = stringResource(R.string.ai_access_session_minutes, m)
                                if (m == 30) Button(onClick = { viewModel.startSession(m) }, shapes = ButtonDefaults.shapes()) { Text(label) }
                                else OutlinedButton(onClick = { viewModel.startSession(m) }, shapes = ButtonDefaults.shapes()) { Text(label) }
                            }
                        }
                    } else {
                        val (min, sec) = mmss(((s.endsAtMillis - now) / 1000).coerceAtLeast(0))
                        Text(
                            stringResource(if (s.lineUp) R.string.ai_access_session_on else R.string.ai_access_session_connecting, min, sec),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            FilledTonalButton(onClick = viewModel::extendSession, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.ai_access_extend)) }
                            OutlinedButton(onClick = viewModel::stopSession, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.ai_access_stop)) }
                        }
                    }
                }
            }

            // ── Let AI apps make changes ──
            item {
                GlassPreferenceSwitch(
                    title = stringResource(R.string.ai_access_allow_changes_title),
                    subtitle = stringResource(R.string.ai_access_allow_changes_body),
                    checked = allowChanges,
                    onCheckedChange = viewModel::setAllowChanges,
                    position = ListItemPosition.Single,
                    leadingIcon = { IconTile(Iconax.Padlock, amber_light, amber_dark) }
                )
            }

            // ── Connect an AI app ──
            item {
                GlassGroupedColumn(position = ListItemPosition.Single) {
                    BlockHeader(Iconax.Share, blue_light, blue_dark, stringResource(R.string.ai_access_connect_title))
                    Text(stringResource(R.string.ai_access_connect_step1), style = MaterialTheme.typography.bodyMedium)
                    CopyableAddress(connectorUrl, stringResource(R.string.ai_access_copy_url)) { clipboard.setText(AnnotatedString(connectorUrl)) }
                    Text(stringResource(R.string.ai_access_connect_step2), style = MaterialTheme.typography.bodyMedium)
                    val code = state.pairingCode
                    val codeLeft = ((state.pairingExpiresAtMillis - now) / 1000).coerceAtLeast(0)
                    if (code != null && codeLeft > 0) {
                        val a11y = stringResource(R.string.ai_access_code_a11y, code.toList().joinToString(" "))
                        Text(
                            code.chunked(3).joinToString(" "),
                            style = MaterialTheme.typography.displaySmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            modifier = Modifier.semantics { contentDescription = a11y }
                        )
                        val (min, sec) = mmss(codeLeft)
                        Text(
                            stringResource(R.string.ai_access_code_left, min, sec),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(onClick = viewModel::newPairingCode, enabled = !state.busy, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(if (code != null && codeLeft > 0) R.string.ai_access_new_code else R.string.ai_access_get_code))
                    }
                }
            }

            // ── Dashboard ──
            item {
                GlassGroupedColumn(position = ListItemPosition.Single) {
                    BlockHeader(Iconax.Chart2, teal_light, teal_dark, stringResource(R.string.ai_access_dashboard_title))
                    Text(stringResource(R.string.ai_access_dashboard_body), style = MaterialTheme.typography.bodyMedium)
                    CopyableAddress(dashboardUrl, stringResource(R.string.ai_access_copy_dashboard)) { clipboard.setText(AnnotatedString(dashboardUrl)) }
                }
            }

            // ── Connected apps ──
            item {
                SectionHeaderV2(
                    title = stringResource(R.string.ai_access_connected_title),
                    action = {
                        TextButton(onClick = { viewModel.refreshConnections() }, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(R.string.ai_access_refresh))
                        }
                    }
                )
            }
            if (state.connections.isEmpty()) {
                item {
                    GlassGroupedRow(position = ListItemPosition.Single) {
                        if (state.loadingConnections) {
                            LoadingIndicator(modifier = Modifier.size(Dimensions.Icon.medium))
                        } else {
                            Icon(
                                Iconax.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(Dimensions.Icon.medium)
                            )
                        }
                        RowLabels(
                            title = stringResource(if (state.loadingConnections) R.string.ai_access_loading else R.string.ai_access_none_connected)
                        )
                    }
                }
            }
            itemsIndexed(state.connections, key = { _, c -> c.id }) { index, c ->
                GlassGroupedRow(
                    position = ListItemPosition.from(index, state.connections.size),
                    modifier = Modifier.animateItem()
                ) {
                    IconTile(Iconax.Link, indigo_light, indigo_dark)
                    RowLabels(
                        title = c.clientName,
                        subtitle = stringResource(
                            R.string.ai_access_connected_on,
                            AppDates.dateFormatter().format(Instant.ofEpochSecond(c.createdAt).atZone(ZoneId.systemDefault()))
                        )
                    )
                    TextButton(
                        onClick = { viewModel.revoke(c.id) },
                        enabled = !state.busy,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shapes = ButtonDefaults.shapes()
                    ) { Text(stringResource(R.string.ai_access_disconnect)) }
                }
            }

            // ── Privacy ──
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Icon(
                        Iconax.SecuritySafe,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(Dimensions.Icon.inline)
                    )
                    Text(
                        stringResource(R.string.ai_access_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ── Use your own relay ──
            item {
                GlassGroupedRow(
                    position = if (showRelay) ListItemPosition.Top else ListItemPosition.Single,
                    onClick = { showRelay = !showRelay }
                ) {
                    IconTile(Iconax.Setting2, grey_light, grey_dark)
                    RowLabels(title = stringResource(R.string.ai_access_relay_title))
                    Icon(
                        if (showRelay) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (showRelay) {
                item {
                    GlassGroupedColumn(position = ListItemPosition.Bottom) {
                        Text(
                            stringResource(R.string.ai_access_relay_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val locked = session != null
                        TextField(
                            value = relayInput,
                            onValueChange = { relayInput = it },
                            label = { Text(stringResource(R.string.ai_access_relay_label)) },
                            singleLine = true,
                            enabled = !locked,
                            isError = state.message == R.string.ai_access_relay_invalid,
                            supportingText = if (state.message == R.string.ai_access_relay_invalid) {
                                { Text(stringResource(R.string.ai_access_relay_invalid)) }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = MaterialTheme.shapes.large,
                            colors = tonalTextFieldColors(MaterialTheme.colorScheme.surfaceContainerHigh),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (locked) {
                            Text(
                                stringResource(R.string.ai_access_relay_busy),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            FilledTonalButton(onClick = { viewModel.setRelayUrl(relayInput) }, enabled = !locked && relayInput.trim() != relayUrl, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(R.string.ai_access_relay_save))
                            }
                            if (relayUrl != AiRelayClient.DEFAULT_RELAY_URL) {
                                TextButton(onClick = { viewModel.setRelayUrl(AiRelayClient.DEFAULT_RELAY_URL) }, enabled = !locked, shapes = ButtonDefaults.shapes()) {
                                    Text(stringResource(R.string.ai_access_relay_reset))
                                }
                            }
                        }
                    }
                }
            }
            item {
                TextButton(
                    onClick = { confirmReset = true },
                    enabled = !state.busy,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shapes = ButtonDefaults.shapes()
                ) {
                    Icon(Iconax.Trash, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.inline))
                    Spacer(Modifier.width(Spacing.sm))
                    Text(stringResource(R.string.ai_access_disconnect_all))
                }
            }
        }
    }

    if (confirmReset) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.ai_access_disconnect_all_title),
            message = stringResource(R.string.ai_access_disconnect_all_body),
            confirmLabel = stringResource(R.string.ai_access_disconnect_all_confirm),
            onConfirm = { confirmReset = false; viewModel.disconnectEverything() },
            dismissLabel = stringResource(android.R.string.cancel),
            onDismiss = { confirmReset = false },
            icon = Iconax.Trash,
            destructive = true
        )
    }
}

/** The icon tile and title that open a block. */
@Composable
private fun BlockHeader(icon: ImageVector, tile: Color, glyph: Color, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        IconTile(icon = icon, containerColor = tile, contentColor = glyph)
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun CopyableAddress(address: String, copyLabel: String, onCopy: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.large)
            .padding(start = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // URLs read left-to-right; under RTL a trailing "/" otherwise jumps to the front.
        Text(
            address,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onCopy, shapes = IconButtonDefaults.shapes()) { Icon(Iconax.Copy, copyLabel) }
    }
}
