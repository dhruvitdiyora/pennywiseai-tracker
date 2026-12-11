package com.pennywiseai.tracker.presentation.unrecognized

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.parser.core.ParsedTransaction
import com.pennywiseai.parser.core.TransactionType
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.UnrecognizedSmsEntity
import com.pennywiseai.tracker.data.notification.BankNotificationConfig
import com.pennywiseai.tracker.domain.model.draft
import com.pennywiseai.tracker.navigation.AddTransaction
import com.pennywiseai.tracker.navigation.toRoute
import com.pennywiseai.tracker.presentation.rules.UtilityHeroCard
import com.pennywiseai.tracker.ui.animations.StaggeredEntrance
import com.pennywiseai.tracker.ui.animations.rememberEntranceDone
import com.pennywiseai.tracker.ui.animations.staggerDelayMs
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.SubtitleTag
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.mascot.Mascot
import com.pennywiseai.tracker.ui.components.mascot.MascotShape
import com.pennywiseai.tracker.ui.components.skeleton.TransactionItemSkeleton
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.BrandIcons
import com.pennywiseai.tracker.ui.icons.iconax.Bag
import com.pennywiseai.tracker.ui.icons.iconax.DirectInbox
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Magicpen
import com.pennywiseai.tracker.ui.icons.iconax.MessageQuestion
import com.pennywiseai.tracker.ui.icons.iconax.Search
import com.pennywiseai.tracker.ui.icons.iconax.Send
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/*
 * Unrecognized SMS, in the Cashiro style: a large collapsing title with a tonal
 * back button, a primary hero card carrying the "show reported" filter and the
 * counts, and each message as a card with the sender, a quoted body and the
 * delete / report actions. Reporting and deleting behave exactly as before.
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnrecognizedSmsScreen(
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    onAddSuggestion: (AddTransaction) -> Unit,
    viewModel: UnrecognizedSmsViewModel = hiltViewModel()
) {
    val unrecognizedMessages by viewModel.unrecognizedMessages.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val showReported by viewModel.showReported.collectAsStateWithLifecycle()
    val formatChanged by viewModel.formatChanged.collectAsStateWithLifecycle()
    val taughtTemplates by viewModel.taughtTemplates.collectAsStateWithLifecycle()
    val taughtSenders by viewModel.taughtSenders.collectAsStateWithLifecycle()
    val autoAddOffers by viewModel.autoAddOffers.collectAsStateWithLifecycle()
    val teach by viewModel.teach.collectAsStateWithLifecycle()
    val inboxPicker by viewModel.inboxPicker.collectAsStateWithLifecycle()
    var showTaughtTemplates by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.notices.collect { snackbarHostState.showSnackbar(context.getString(it)) }
    }
    var selectedMessage by remember { mutableStateOf<UnrecognizedSmsEntity?>(null) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    val lazyListState = rememberLazyListState()

    // Staggered entrance — only animates on first composition
    val hasAnimated = rememberEntranceDone()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(R.string.unrecognized_title),
                hasBackButton = true,
                navigationContent = {
                    TonalNavigationButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.unrecognized_back)
                    )
                },
                hazeState = hazeState
            )
        }
    ) { paddingValues ->
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.content,
                end = Dimensions.Padding.content,
                top = Dimensions.Padding.content + paddingValues.calculateTopPadding(),
                bottom = paddingValues.calculateBottomPadding() + Spacing.Layout.scrollBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            flingBehavior = rememberOverscrollFlingBehavior { lazyListState }
        ) {
            // Header card with info (0ms delay)
            item {
                StaggeredEntrance(delayMs = 0L, skip = hasAnimated) {
                    UtilityHeroCard(
                        icon = Iconax.MessageQuestion,
                        title = stringResource(R.string.unrecognized_header_title),
                        body = stringResource(R.string.unrecognized_header_body)
                    ) {
                        // Filter toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            ShowReportedChip(
                                selected = showReported,
                                onClick = { viewModel.toggleShowReported() }
                            )

                            Spacer(modifier = Modifier.weight(1f))

                            if (unrecognizedMessages.isNotEmpty()) {
                                val reportedCount = unrecognizedMessages.count { it.reported }
                                val unreportedCount = unrecognizedMessages.size - reportedCount

                                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    if (unreportedCount > 0) {
                                        CountPill(
                                            text = pluralStringResource(
                                                R.plurals.unrecognized_new_count,
                                                unreportedCount,
                                                unreportedCount
                                            ),
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    if (reportedCount > 0) {
                                        CountPill(
                                            text = pluralStringResource(
                                                R.plurals.unrecognized_reported_count,
                                                reportedCount,
                                                reportedCount
                                            ),
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                if (viewModel.canReadInbox) {
                                    TextButton(onClick = viewModel::openInboxPicker, shapes = ButtonDefaults.shapes()) {
                                        Icon(Iconax.Search, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                                        Spacer(modifier = Modifier.width(Spacing.xs))
                                        // One line beside the chips (#417).
                                        Text(stringResource(R.string.teach_find_message), maxLines = 1)
                                    }
                                }
                                if (taughtTemplates.isNotEmpty()) {
                                    TextButton(onClick = { showTaughtTemplates = true }, shapes = ButtonDefaults.shapes()) {
                                        Text(stringResource(R.string.teach_taught_count, taughtTemplates.size))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // The offer waits here because a confirmation often comes from an alert, which has no room to ask.
            items(autoAddOffers, key = { "auto_add_${it.key}" }) { sender ->
                GlassCard(modifier = Modifier.fillMaxWidth().animateItem()) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(
                            text = stringResource(R.string.teach_auto_add_offer, sender.name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.teach_auto_add_offer_support),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Button(onClick = { viewModel.setAutoAdd(sender, true) }, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(R.string.teach_auto_add_turn_on))
                            }
                            TextButton(onClick = { viewModel.dismissAutoAddOffer(sender) }, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(R.string.teach_auto_add_not_now))
                            }
                        }
                    }
                }
            }

            // Loading State — skeleton items
            if (isLoading) {
                items(4) {
                    UnrecognizedSmsItemSkeleton()
                }
            } else if (unrecognizedMessages.isEmpty()) {
                // Empty State
                item {
                    PennyWiseEmptyState(
                        icon = Iconax.DirectInbox,
                        headline = stringResource(R.string.unrecognized_empty_title),
                        description = stringResource(R.string.unrecognized_empty_body),
                        mascot = { Mascot(size = Dimensions.Icon.extraLarge, shape = MascotShape.Bubble, interactive = true) }
                    )
                }
            } else {
                // Message items with the first-entrance stagger
                itemsIndexed(
                    items = unrecognizedMessages,
                    key = { _, message -> message.id }
                ) { index, message ->
                    StaggeredEntrance(delayMs = staggerDelayMs(index), skip = hasAnimated, modifier = Modifier.animateItem()) {
                        UnrecognizedSmsItem(
                            message = message,
                            suggestion = suggestions[message.id]?.transaction,
                            onAddSuggestion = {
                                suggestions[message.id]?.let {
                                    if (it.taught) viewModel.addTaught(message) else onAddSuggestion(it.draft().toRoute())
                                }
                            },
                            formatChanged = message.id in formatChanged,
                            onTeach = { viewModel.teachWaiting(message) },
                            onReport = {
                                viewModel.reportMessage(message)
                            },
                            onDelete = {
                                selectedMessage = message
                                showDeleteConfirmation = true
                            }
                        )
                    }
                }
            }
        }
    }

    teach?.let { state ->
        TeachMessageSheet(
            state = state,
            onTap = viewModel::onTeachTap,
            onSelectField = viewModel::onTeachField,
            onSelectType = viewModel::onTeachType,
            onSelectCurrency = viewModel::onTeachCurrency,
            onSelectFormat = viewModel::onTeachFormat,
            onMerchantTyped = viewModel::onTeachMerchantTyped,
            onSave = viewModel::saveTeach,
            onDismiss = viewModel::dismissTeach
        )
    }

    inboxPicker?.let { picker ->
        InboxPickerSheet(
            messages = picker.messages,
            onPick = viewModel::teachFromInbox,
            onDismiss = viewModel::closeInboxPicker
        )
    }

    if (showTaughtTemplates && taughtTemplates.isNotEmpty()) {
        TaughtTemplatesSheet(
            templates = taughtTemplates,
            senders = taughtSenders,
            onAutoAdd = viewModel::setAutoAdd,
            onDelete = viewModel::deleteTemplate,
            onDismiss = { showTaughtTemplates = false }
        )
    }

    // Delete confirmation dialog
    if (showDeleteConfirmation && selectedMessage != null) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.unrecognized_delete_title),
            message = stringResource(R.string.unrecognized_delete_body),
            icon = Iconax.Trash,
            confirmLabel = stringResource(R.string.unrecognized_delete),
            onConfirm = {
                selectedMessage?.let { viewModel.deleteMessage(it) }
                showDeleteConfirmation = false
                selectedMessage = null
            },
            dismissLabel = stringResource(R.string.unrecognized_cancel),
            onDismiss = {
                showDeleteConfirmation = false
                selectedMessage = null
            },
            destructive = true,
        )
    }
}

/**
 * The "show reported" filter, drawn for the primary-container hero card: the
 * selected state is a solid primary chip (a primary-container chip would
 * vanish into the card), idle is the page surface.
 */
@Composable
private fun ShowReportedChip(
    selected: Boolean,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(R.string.unrecognized_show_reported)) },
        leadingIcon = if (selected) {
            {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.small)
                )
            }
        } else {
            null
        },
        // The house chip's selected roles (pennyWiseChipColors) on a surface pill.
        colors = FilterChipDefaults.filterChipColors(
            containerColor = scheme.surface,
            labelColor = scheme.onSurface,
            selectedContainerColor = scheme.secondaryContainer,
            selectedLabelColor = scheme.onSecondaryContainer,
            selectedLeadingIconColor = scheme.onSecondaryContainer
        ),
        border = null
    )
}

/** A small count on the hero card ("3 new", "2 reported"). */
@Composable
private fun CountPill(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun UnrecognizedSmsItem(
    message: UnrecognizedSmsEntity,
    suggestion: ParsedTransaction?,
    onAddSuggestion: (ParsedTransaction) -> Unit,
    formatChanged: Boolean,
    onTeach: () -> Unit,
    onReport: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    GlassCard(
        modifier = modifier.fillMaxWidth()
    ) {
        val context = LocalContext.current
        val displayName = remember(message.sender) { BankNotificationConfig.displayName(context, message.sender) }
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.smd)
        ) {
            // Header with sender and date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The bank's logo when the sender is a known bank, a neutral tile otherwise.
                val knownBank = remember(displayName) { BrandIcons.getIconResource(displayName) != null }
                if (knownBank) {
                    BrandIcon(merchantName = displayName, size = Dimensions.Icon.list)
                } else {
                    IconTile(
                        icon = Iconax.MessageQuestion,
                        containerColor = scheme.surfaceContainerHighest,
                        contentColor = scheme.onSurfaceVariant,
                        size = Dimensions.Icon.list,
                        glyphSize = Dimensions.Icon.inline
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = message.receivedAt.format(
                            AppDates.dateTimeFormatter()
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }

                if (message.reported) {
                    SubtitleTag(
                        text = stringResource(R.string.unrecognized_reported_badge),
                        color = scheme.onSurfaceVariant
                    )
                }
            }

            // Message content (truncated), set apart like a quoted message
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = scheme.surface
            ) {
                Text(
                    text = CurrencyFormatter.maskAmountsIn(message.smsBody),
                    modifier = Modifier.padding(Spacing.smd),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    color = scheme.onSurface
                )
            }

            suggestion?.let { tx ->
                SuggestionLine(tx, onAdd = { onAddSuggestion(tx) })
            }

            if (formatChanged) {
                Text(
                    text = stringResource(R.string.teach_format_changed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = scheme.error
                    )
                ) {
                    Icon(
                        Iconax.Bag,
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.small)
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.unrecognized_delete))
                }

                if (!message.reported) {
                    Spacer(modifier = Modifier.width(Spacing.sm))

                    FilledTonalButton(
                        onClick = onReport,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer
                        )
                    ) {
                        Icon(
                            Iconax.Send,
                            contentDescription = null,
                            modifier = Modifier.size(Dimensions.Icon.small)
                        )
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text(stringResource(R.string.unrecognized_report))
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                FilledTonalButton(onClick = onTeach, shapes = ButtonDefaults.shapes()) {
                    Icon(
                        Iconax.Magicpen,
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.small)
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.teach_action))
                }
            }
        }
    }
}

/** "Looks like: ₹500.00 debit · Test Store · ••1234" with an Add action (#994). */
@Composable
private fun SuggestionLine(tx: ParsedTransaction, onAdd: () -> Unit) {
    val amount = CurrencyFormatter.formatCurrency(tx.amount, tx.currency)
    val parts = listOfNotNull(
        if (tx.type == TransactionType.INCOME) stringResource(R.string.unrecognized_suggestion_credit, amount)
        else stringResource(R.string.unrecognized_suggestion_debit, amount),
        tx.merchant,
        tx.accountLast4?.let { "••$it" }
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.unrecognized_suggestion, parts.joinToString(" · ")),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onAdd, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.unrecognized_suggestion_add))
        }
    }
}

@Composable
private fun UnrecognizedSmsItemSkeleton(
    modifier: Modifier = Modifier
) {
    TransactionItemSkeleton(modifier = modifier)
}
