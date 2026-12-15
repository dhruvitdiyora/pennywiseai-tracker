package com.pennywiseai.tracker.presentation.rules

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.rules.RuleSharingCodec
import com.pennywiseai.tracker.domain.model.rule.TransactionRule
import com.pennywiseai.tracker.domain.usecase.BatchApplyResult
import com.pennywiseai.tracker.domain.usecase.DryRunResult
import com.pennywiseai.tracker.presentation.accounts.AccountMenuItem
import com.pennywiseai.tracker.presentation.accounts.glassRowColor
import com.pennywiseai.tracker.presentation.people.PeopleExtendedFab
import com.pennywiseai.tracker.presentation.people.PeopleTonalActionButton
import com.pennywiseai.tracker.presentation.settings.SettingsSection
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.PennyWiseAlertDialog
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.SubtitleTag
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.components.pennyWiseSwitchColors
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Copy
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.ExportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Eye
import com.pennywiseai.tracker.ui.icons.iconax.Filter
import com.pennywiseai.tracker.ui.icons.iconax.History
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.ImportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.Magicpen
import com.pennywiseai.tracker.ui.icons.iconax.RefreshArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RulesScreen(
    onNavigateBack: () -> Unit,
    offerApplyRuleId: String? = null,
    onNavigateToCreateRule: () -> Unit,
    onNavigateToEditRule: (String) -> Unit,
    onNavigateToDuplicateRule: (String) -> Unit,
    viewModel: RulesViewModel = hiltViewModel()
) {
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val baseCurrency by viewModel.baseCurrency.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val batchApplyProgress by viewModel.batchApplyProgress.collectAsStateWithLifecycle()
    val batchApplyResult by viewModel.batchApplyResult.collectAsStateWithLifecycle()
    val dryRunResult by viewModel.dryRunResult.collectAsStateWithLifecycle()
    val sharingMessage by viewModel.sharingMessage.collectAsStateWithLifecycle()
    var showOverflowMenu by remember { mutableStateOf(false) }

    // Rule sharing (#741). CreateDocument/OpenDocument keep the file in the
    // user's own storage — nothing leaves the device unless they share it.
    val exportRulesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(RuleSharingCodec.MIME_TYPE)
    ) { uri -> uri?.let { viewModel.exportRules(it) } }
    val importRulesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importRules(it) } }

    var showBatchApplyDialog by remember { mutableStateOf(false) }
    var selectedRuleForBatch by remember { mutableStateOf<TransactionRule?>(null) }

    // A rule just created: open its apply-to-past sheet once, and only if it would change something.
    var offerHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(offerApplyRuleId, rules) {
        val rule = rules.firstOrNull { it.id == offerApplyRuleId }
        if (offerHandled || rule == null) return@LaunchedEffect
        val preview = if (rule.isActive) viewModel.previewWithMatches(rule) else null
        // Handled only once the preview is back, so a list change mid-preview runs it again.
        offerHandled = true
        // Not over a sheet the user opened meanwhile.
        if (preview != null && !showBatchApplyDialog) {
            viewModel.showPreview(preview)
            selectedRuleForBatch = rule
            showBatchApplyDialog = true
        }
    }

    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    val lazyListState = rememberLazyListState()
    // The create button carries its label only while the list is at the top.
    val fabExpanded by remember { derivedStateOf { lazyListState.firstVisibleItemIndex == 0 } }
    val fabVisible by rememberFabStackVisible(lazyListState)

    var showResetDialog by remember { mutableStateOf(false) }

    val onCreateRule: () -> Unit = onNavigateToCreateRule

    // Group rules by purpose for better organisation (same matching as before).
    val ruleGroups = remember(rules) {
        rules.groupBy { ruleGroupTitle(it) }.entries.toList()
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            CustomTitleTopAppBar(
                revealAmountsAction = false, // shows no amounts
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(R.string.rules_title),
                hasBackButton = true,
                navigationContent = {
                    TonalNavigationButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.rules_navigate_back),
                    )
                },
                actionContent = {
                    // The menu is anchored to the button; the screen gutter sits on
                    // the box so the menu lines up with the button itself.
                    Box(modifier = Modifier.padding(end = Dimensions.Padding.content)) {
                        PeopleTonalActionButton(
                            onClick = { showOverflowMenu = true },
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.rules_more_options),
                            endPadding = Dimensions.Padding.none,
                        )
                        PennyWiseDropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            AccountMenuItem(
                                text = stringResource(R.string.rules_menu_export),
                                icon = Iconax.ExportArrow01,
                                onClick = {
                                    showOverflowMenu = false
                                    if (RuleSharingCodec.exportable(rules).isEmpty()) {
                                        viewModel.reportNothingToExport()
                                    } else {
                                        exportRulesLauncher.launch(
                                            "kharcha-paani-rules.${RuleSharingCodec.FILE_EXTENSION}"
                                        )
                                    }
                                },
                            )
                            AccountMenuItem(
                                text = stringResource(R.string.rules_menu_import),
                                icon = Iconax.ImportArrow01,
                                onClick = {
                                    showOverflowMenu = false
                                    // Some file pickers don't offer JSON files under the
                                    // strict MIME type, so accept anything and let the
                                    // decoder reject what isn't a rule set.
                                    importRulesLauncher.launch(arrayOf("*/*"))
                                },
                            )
                            AccountMenuItem(
                                text = stringResource(R.string.rules_menu_reset),
                                icon = Iconax.RefreshArrow01,
                                onClick = {
                                    showOverflowMenu = false
                                    showResetDialog = true
                                },
                            )
                        }
                    }
                },
                hazeState = hazeState
            )
        },
        floatingActionButton = {
            // Hides while scrolling down (see rememberFabStackVisible).
            AnimatedVisibility(
                visible = fabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                PeopleExtendedFab(
                    label = stringResource(R.string.rules_create_cd),
                    onClick = onCreateRule,
                    expanded = fabExpanded,
                )
            }
        }
    ) { paddingValues ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState)
                    .background(MaterialTheme.colorScheme.background)
                    .overScrollVertical(),
                contentPadding = PaddingValues(
                    start = Dimensions.Padding.content,
                    end = Dimensions.Padding.content,
                    top = Dimensions.Padding.content + paddingValues.calculateTopPadding(),
                    bottom = paddingValues.calculateBottomPadding() +
                        Dimensions.Component.fabScrollClearance
                ),
                state = lazyListState,
                flingBehavior = rememberOverscrollFlingBehavior { lazyListState },
                verticalArrangement = Arrangement.spacedBy(Spacing.Layout.sectionGap)
            ) {
                item(key = "hero") {
                    UtilityHeroCard(
                        icon = Iconax.Magicpen,
                        title = stringResource(R.string.rules_auto_categorization_title),
                        body = stringResource(R.string.rules_auto_categorization_body),
                    )
                }

                if (rules.isEmpty()) {
                    item(key = "empty") {
                        PennyWiseEmptyState(
                            icon = Iconax.Magicpen,
                            headline = stringResource(R.string.utility_rules_empty_title),
                            description = stringResource(R.string.utility_rules_empty_body),
                            actionLabel = stringResource(R.string.rules_create_cd),
                            onAction = onCreateRule,
                        )
                    }
                }

                ruleGroups.forEach { (titleRes, groupRules) ->
                    item(key = titleRes) {
                        SettingsSection(title = stringResource(titleRes)) {
                            GroupedList {
                                groupRules.forEachIndexed { index, rule ->
                                    // Counted again once the rule has run over past transactions.
                                    val usageCount by remember(rule.id, batchApplyResult) {
                                        viewModel.getRuleApplicationCount(rule.id)
                                    }.collectAsStateWithLifecycle(initialValue = null)
                                    RuleRow(
                                        rule = rule,
                                        usageCount = usageCount,
                                        baseCurrency = baseCurrency,
                                        position = ListItemPosition.from(index, groupRules.size),
                                        onToggle = { isActive ->
                                            viewModel.toggleRule(rule.id, isActive)
                                        },
                                        onEdit = {
                                            onNavigateToEditRule(rule.id)
                                        },
                                        onDuplicate = {
                                            onNavigateToDuplicateRule(rule.id)
                                        },
                                        onDelete = {
                                            viewModel.deleteRule(rule.id)
                                        },
                                        onApplyToPast = {
                                            // A sheet closed without its own dismiss (a rotation) leaves its preview behind.
                                            viewModel.clearBatchApplyResult()
                                            selectedRuleForBatch = rule
                                            showBatchApplyDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Help text at the bottom
                item(key = "footer") {
                    Text(
                        text = stringResource(R.string.rules_footer_info),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Spacing.md)
                    )
                }
            }
        }
    }

    sharingMessage?.let { message ->
        PennyWiseAlertDialog(
            onDismissRequest = { viewModel.clearSharingMessage() },
            icon = { Icon(Iconax.Information, contentDescription = null) },
            title = { Text(stringResource(R.string.rules_title)) },
            text = { Text(message.map { it.asString() }.joinToString(" ")) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearSharingMessage() }) {
                    Text(stringResource(R.string.rules_ok))
                }
            }
        )
    }

    if (showResetDialog) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.rules_reset_title),
            message = stringResource(R.string.rules_reset_body),
            confirmLabel = stringResource(R.string.rules_reset),
            onConfirm = {
                viewModel.resetToDefaults()
                showResetDialog = false
            },
            dismissLabel = stringResource(R.string.rules_cancel),
            onDismiss = { showResetDialog = false },
            icon = Iconax.RefreshArrow01,
            destructive = true
        )
    }

    // Batch Apply Dialog
    if (showBatchApplyDialog && selectedRuleForBatch != null) {
        BatchApplyDialog(
            rule = selectedRuleForBatch!!,
            progress = batchApplyProgress,
            result = batchApplyResult,
            dryRunResult = dryRunResult,
            isLoading = isLoading,
            onDismiss = {
                showBatchApplyDialog = false
                selectedRuleForBatch = null
                viewModel.clearBatchApplyResult()
            },
            onPreview = {
                viewModel.previewRule(selectedRuleForBatch!!)
            },
            onApplyToAll = {
                viewModel.applyRuleToPastTransactions(selectedRuleForBatch!!, applyToUncategorizedOnly = false)
            },
            onApplyToUncategorized = {
                viewModel.applyRuleToPastTransactions(selectedRuleForBatch!!, applyToUncategorizedOnly = true)
            }
        )
    }
}

/**
 * The purpose group a rule is listed under. The built-in templates are grouped by
 * their (English, shipped) name; a custom rule is never matched on its name, since
 * a user-chosen "Rent split" is not the built-in rent rule, so it lands in "Custom".
 */
@StringRes
private fun ruleGroupTitle(rule: TransactionRule): Int {
    if (!rule.isSystemTemplate) return R.string.rules_group_custom
    return when {
        rule.name.contains("Food", ignoreCase = true) ||
            rule.name.contains("Fuel", ignoreCase = true) -> R.string.rules_group_daily

        rule.name.contains("Salary", ignoreCase = true) ||
            rule.name.contains("Cashback", ignoreCase = true) -> R.string.rules_group_income

        rule.name.contains("Rent", ignoreCase = true) ||
            rule.name.contains("EMI", ignoreCase = true) ||
            rule.name.contains("Subscription", ignoreCase = true) -> R.string.rules_group_recurring

        rule.name.contains("Investment", ignoreCase = true) ||
            rule.name.contains("Transfer", ignoreCase = true) -> R.string.rules_group_banking

        rule.name.contains("Healthcare", ignoreCase = true) -> R.string.rules_group_healthcare

        else -> R.string.rules_group_other
    }
}

/**
 * One clause of a rule: a small WHEN / THEN tag, then the clause in words, on a
 * tonal row joined to its partner. THEN is the rule's effect, so its tag takes the
 * accent while the rule is on; an off rule's clauses stay neutral.
 */
@Composable
private fun RuleClause(
    label: String,
    text: String,
    position: ListItemPosition,
    emphasized: Boolean,
    active: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = emphasized && active
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = position.toShape(),
        color = scheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.smd, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (accent) scheme.primary else scheme.surfaceContainerLowest,
                contentColor = if (accent) scheme.onPrimary else scheme.onSurfaceVariant
            ) {
                Text(
                    text = label.uppercase(java.util.Locale.getDefault()),
                    style = PennyWiseText.overline,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xxs)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (accent) FontWeight.SemiBold else null,
                color = scheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun String.capitalized(): String = replaceFirstChar { it.titlecase(java.util.Locale.getDefault()) }

/**
 * One rule as a row of a connected group: its name, description, the plain-language
 * summary and a priority tag on the left; the per-rule menu (active rules only) and
 * the on/off switch on the right.
 */
// The starter rule is stored in English: RuleTemplateService seeds it and the
// grouping above matches on its name. Show it in the app's language until the
// user edits it.
private const val STARTER_RULE_NAME = "Small Payments to Food"
private const val STARTER_RULE_DESCRIPTION = "Categorize small expense payments (under 200) as Food & Dining"

@Composable
private fun com.pennywiseai.tracker.domain.model.rule.TransactionRule.displayName(): String =
    if (isSystemTemplate && name == STARTER_RULE_NAME) stringResource(R.string.rule_template_small_payments_name) else name

@Composable
private fun com.pennywiseai.tracker.domain.model.rule.TransactionRule.displayDescription(currency: String): String? =
    if (isSystemTemplate && name == STARTER_RULE_NAME && description == STARTER_RULE_DESCRIPTION)
        stringResource(R.string.rule_template_small_payments_description_amount, ruleAmountText("200", currency))
    else description

@Composable
internal fun RuleRow(
    rule: TransactionRule,
    baseCurrency: String,
    position: ListItemPosition,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onApplyToPast: () -> Unit,
    /** Transactions the rule has changed; null until counted. */
    usageCount: Int? = null
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showActionsMenu by remember { mutableStateOf(false) }

    GroupedRow(
        position = position,
        containerColor = glassRowColor(),
        minHeight = Dimensions.Component.listItemMinHeightTwoLine,
        contentPadding = PaddingValues(
            start = Spacing.md,
            end = Spacing.md,
            top = Spacing.sm,
            bottom = Spacing.sm
        ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(
                text = rule.displayName(),
                style = PennyWiseText.rowTitle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            rule.displayDescription(baseCurrency)?.let { description ->
                Text(
                    text = description,
                    style = PennyWiseText.rowSubtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // What the rule does, from its own conditions and actions (upstream #1504):
            // a WHEN clause and a THEN clause, joined like our grouped rows.
            val whenText = ruleConditionsText(rule.conditions, baseCurrency)
            val thenText = ruleActionsText(rule.actions)
            if (whenText != null || thenText != null) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
                    val clauseCount = listOfNotNull(whenText, thenText).size
                    whenText?.let {
                        RuleClause(
                            label = stringResource(R.string.rules_when),
                            text = it.capitalized(),
                            position = ListItemPosition.from(0, clauseCount),
                            emphasized = false,
                            active = rule.isActive
                        )
                    }
                    thenText?.let {
                        RuleClause(
                            label = stringResource(R.string.rules_then),
                            text = it.capitalized(),
                            position = ListItemPosition.from(clauseCount - 1, clauseCount),
                            emphasized = true,
                            active = rule.isActive
                        )
                    }
                }
            }

            // How often it has run, and its priority when that isn't the default.
            if (usageCount != null || rule.priority != 100) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    usageCount?.let { count ->
                        SubtitleTag(
                            text = pluralStringResource(R.plurals.rules_used_times, count, count),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (rule.priority != 100) {
                        SubtitleTag(
                            text = stringResource(R.string.rules_priority_badge, rule.priority),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // More actions menu - only show when rule is active
        if (rule.isActive) {
            Box {
                IconButton(onClick = { showActionsMenu = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.rules_more_actions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                PennyWiseDropdownMenu(
                    expanded = showActionsMenu,
                    onDismissRequest = { showActionsMenu = false }
                ) {
                    // Edit rule
                    AccountMenuItem(
                        text = stringResource(R.string.rules_menu_edit),
                        icon = Iconax.Edit2,
                        onClick = {
                            showActionsMenu = false
                            onEdit()
                        }
                    )

                    // Duplicate rule (opens the editor prefilled as a new rule)
                    AccountMenuItem(
                        text = stringResource(R.string.rules_menu_duplicate),
                        icon = Iconax.Copy,
                        onClick = {
                            showActionsMenu = false
                            onDuplicate()
                        }
                    )

                    // Apply to past transactions: only a rule that's on (upstream: an off rule
                    // applying itself to history would contradict its own switch).
                    if (rule.isActive) {
                        AccountMenuItem(
                            text = stringResource(R.string.rules_menu_apply_past),
                            icon = Iconax.History,
                            onClick = {
                                showActionsMenu = false
                                onApplyToPast()
                            }
                        )
                    }

                    // Only show delete for custom rules
                    if (!rule.isSystemTemplate) {
                        AccountMenuItem(
                            text = stringResource(R.string.rules_delete_title),
                            icon = Iconax.Trash,
                            destructive = true,
                            onClick = {
                                showActionsMenu = false
                                showDeleteDialog = true
                            }
                        )
                    }
                }
            }
        }

        Switch(
            checked = rule.isActive,
            onCheckedChange = onToggle,
            colors = pennyWiseSwitchColors(),
        )
    }

    if (showDeleteDialog) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.rules_delete_title),
            message = stringResource(R.string.rules_delete_body, rule.displayName()),
            confirmLabel = stringResource(R.string.rules_delete),
            onConfirm = {
                onDelete()
                showDeleteDialog = false
            },
            dismissLabel = stringResource(R.string.rules_cancel),
            onDismiss = { showDeleteDialog = false },
            icon = Iconax.Trash,
            destructive = true
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BatchApplyDialog(
    rule: TransactionRule,
    progress: Pair<Int, Int>?,
    result: BatchApplyResult?,
    dryRunResult: DryRunResult?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onPreview: () -> Unit,
    onApplyToAll: () -> Unit,
    onApplyToUncategorized: () -> Unit
) {
    val title = when {
        progress != null -> stringResource(R.string.rules_batch_applying)
        isLoading && dryRunResult == null -> stringResource(R.string.rules_batch_previewing)
        dryRunResult != null && result == null -> stringResource(R.string.rules_batch_preview_title, rule.displayName())
        else -> stringResource(R.string.rules_batch_title)
    }

    PennyWiseAlertDialog(
        onDismissRequest = {
            if (progress == null && !isLoading) {
                onDismiss()
            }
        },
        icon = { Icon(Iconax.History, contentDescription = null) },
        title = { Text(text = title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                when {
                    // Loading preview
                    isLoading && dryRunResult == null && progress == null && result == null -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(stringResource(R.string.rules_batch_scanning), style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    // Preview result (dry run) — before actual apply
                    dryRunResult != null && result == null && progress == null -> {
                        if (dryRunResult.totalMatched == 0) {
                            Text(
                                text = stringResource(R.string.rules_batch_no_matches, dryRunResult.totalScanned),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            Text(
                                text = pluralStringResource(R.plurals.rules_batch_scanned, dryRunResult.totalScanned, dryRunResult.totalScanned),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.rules_batch_would_update, dryRunResult.totalWouldUpdate),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                            if (dryRunResult.totalWouldBlock > 0) {
                                Text(
                                    text = stringResource(R.string.rules_batch_would_block, dryRunResult.totalWouldBlock),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            if (dryRunResult.samples.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.xs))
                                Text(
                                    text = stringResource(R.string.rules_batch_sample_changes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                dryRunResult.samples.take(5).forEach { diff ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.medium,
                                        color = if (diff.isBlock)
                                            MaterialTheme.colorScheme.errorContainer
                                        else
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(Spacing.smd),
                                            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                        ) {
                                            val orig = diff.original
                                            Text(
                                                text = "${orig.merchantName} - ${com.pennywiseai.tracker.utils.CurrencyFormatter.formatCurrency(orig.amount, orig.currency)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                            if (diff.isBlock) {
                                                Text(
                                                    text = stringResource(R.string.rules_batch_sample_blocked),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            } else if (diff.modified != null) {
                                                val mod = diff.modified
                                                if (orig.category != mod.category) {
                                                    Text(
                                                        text = stringResource(R.string.rules_batch_change_category, categoryLabel(orig.category), categoryLabel(mod.category)),
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                                if (orig.merchantName != mod.merchantName) {
                                                    Text(
                                                        text = stringResource(R.string.rules_batch_change_merchant, orig.merchantName, mod.merchantName),
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                                if (orig.transactionType != mod.transactionType) {
                                                    Text(
                                                        text = stringResource(R.string.rules_batch_change_type, orig.transactionType, mod.transactionType),
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                                if (orig.description != mod.description) {
                                                    Text(
                                                        text = stringResource(
                                                            R.string.rules_batch_change_description,
                                                            orig.description ?: stringResource(R.string.rules_batch_none),
                                                            mod.description ?: stringResource(R.string.rules_batch_none)
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                                if (diff.tagChanges.isNotEmpty()) {
                                                    Text(
                                                        text = stringResource(R.string.rules_batch_change_tags, diff.tagChanges.joinToString(", ")),
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (dryRunResult.totalMatched > 5) {
                                    Text(
                                        text = stringResource(R.string.rules_batch_and_more, dryRunResult.totalMatched - 5),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Initial state — show options with preview button
                    progress == null && result == null -> {
                        Text(
                            text = stringResource(R.string.rules_batch_confirm, rule.displayName()),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = stringResource(R.string.rules_batch_preview_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Processing state
                    progress != null -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = pluralStringResource(R.plurals.rules_batch_processing, progress.second, progress.first, progress.second),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    // Result state
                    result != null -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (result.errors.isEmpty()) Icons.Rounded.CheckCircle else Iconax.Danger,
                                    contentDescription = null,
                                    tint = if (result.errors.isEmpty())
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = stringResource(R.string.rules_batch_completed),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.sm))

                            Text(
                                text = stringResource(R.string.rules_batch_result_processed, result.totalProcessed),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = stringResource(R.string.rules_batch_result_updated, result.totalUpdated),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                            if (result.totalDeleted > 0) {
                                Text(
                                    text = stringResource(R.string.rules_batch_result_blocked, result.totalDeleted),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (result.errors.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.rules_batch_result_errors, result.errors.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                // Loading — no buttons
                isLoading -> {}

                // Preview result — show Apply or Cancel
                dryRunResult != null && result == null && progress == null -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.rules_cancel)) }
                        if (dryRunResult.totalMatched > 0) {
                            TextButton(onClick = onApplyToUncategorized, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.rules_batch_apply_uncategorized)) }
                            TextButton(onClick = onApplyToAll, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.rules_batch_apply_all)) }
                        }
                    }
                }

                // Initial state — show Preview + direct apply buttons
                progress == null && result == null -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.rules_cancel)) }
                        FilledTonalButton(onClick = onPreview) {
                            Icon(Iconax.Eye, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                            Spacer(modifier = Modifier.width(Spacing.xs))
                            Text(stringResource(R.string.rules_batch_preview))
                        }
                    }
                }

                // Done — close button
                result != null -> {
                    TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.rules_close)) }
                }
            }
        }
    )
}
