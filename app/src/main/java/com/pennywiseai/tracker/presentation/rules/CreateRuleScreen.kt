package com.pennywiseai.tracker.presentation.rules

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.domain.model.rule.*
import com.pennywiseai.tracker.presentation.add.AddSaveBar
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.QuickCategoryPickerSheet
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.pennyWiseSegmentedButtonColors
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.Filter
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Magicpen
import com.pennywiseai.tracker.ui.icons.iconax.Search
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.util.UUID

/**
 * Transaction-type options for rule condition/action pickers: stored enum name → display label.
 * Labels mirror the [com.pennywiseai.tracker.data.database.entity.TransactionType] names (e.g.
 * EXPENSE → "Expense") so what the user picks matches what the rule stores and applies.
 * Only the label is translated; the stored value stays the enum name.
 */
internal val RULE_TRANSACTION_TYPE_OPTIONS: List<Pair<String, Int>> = listOf(
    "INCOME" to R.string.rules_type_income,
    "EXPENSE" to R.string.rules_type_expense,
    "CREDIT" to R.string.rules_type_credit,
    "TRANSFER" to R.string.rules_type_transfer,
    "INVESTMENT" to R.string.rules_type_investment
)

/** User-facing label for a stored transaction-type value, falling back to the raw value. */
@Composable
internal fun ruleTransactionTypeLabel(value: String): String =
    RULE_TRANSACTION_TYPE_OPTIONS.firstOrNull { it.first.equals(value, ignoreCase = true) }
        ?.let { stringResource(it.second) }
        ?: value

/** Day-of-week condition values ("1" = Monday) → short display label. */
internal val RULE_DAYS_OF_WEEK: List<Pair<String, Int>> = listOf(
    "1" to R.string.rules_day_mon,
    "2" to R.string.rules_day_tue,
    "3" to R.string.rules_day_wed,
    "4" to R.string.rules_day_thu,
    "5" to R.string.rules_day_fri,
    "6" to R.string.rules_day_sat,
    "7" to R.string.rules_day_sun
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateRuleScreen(
    onNavigateBack: () -> Unit,
    onSaveRule: (TransactionRule) -> Unit,
    existingRule: TransactionRule? = null,
    // True only when editing a saved rule. A duplicate passes a prefilled [existingRule]
    // (carrying a fresh id) but isEditing = false, so it saves as a brand-new rule.
    // Defaults to false: a non-null prefill must NOT imply edit, or a duplicate that
    // omits this flag would overwrite its source. Callers state edit intent explicitly.
    isEditing: Boolean = false,
    allAccounts: List<RulesViewModel.AccountInfo> = emptyList(),
    categories: List<CategoryEntity> = emptyList(),
    // The main currency, for amounts in the preview sentence (#421).
    baseCurrency: String = "INR"
) {
    var ruleName by remember(existingRule) { mutableStateOf(existingRule?.name ?: "") }
    var description by remember(existingRule) { mutableStateOf(existingRule?.description ?: "") }

    // Initialize conditions list from existing rule or use single default condition
    var conditions by remember(existingRule) {
        mutableStateOf(existingRule?.conditions?.toMutableList() ?: mutableListOf(
            RuleCondition(
                field = TransactionField.AMOUNT,
                operator = ConditionOperator.LESS_THAN,
                value = ""
            )
        ))
    }

    // Initialize actions list from existing rule or use a single default action
    var actions by remember(existingRule) {
        mutableStateOf(
            existingRule?.actions?.takeIf { it.isNotEmpty() }
                ?: listOf(
                    RuleAction(
                        field = TransactionField.CATEGORY,
                        actionType = ActionType.SET,
                        value = ""
                    )
                )
        )
    }

    // Holds a pending switch-to-BLOCK while we confirm discarding the other actions.
    var pendingBlockAction by remember { mutableStateOf<RuleAction?>(null) }

    // Common presets for quick setup
    val commonPresets = listOf(
        R.string.rules_preset_block_otps to {
            ruleName = "Block OTP Messages"
            conditions = mutableListOf(
                RuleCondition(
                    field = TransactionField.SMS_TEXT,
                    operator = ConditionOperator.CONTAINS,
                    value = "OTP"
                )
            )
            actions = listOf(
                RuleAction(
                    field = TransactionField.CATEGORY,
                    actionType = ActionType.BLOCK,
                    value = ""
                )
            )
        },
        R.string.rules_preset_block_small to {
            ruleName = "Block Small Transactions"
            conditions = mutableListOf(
                RuleCondition(
                    field = TransactionField.AMOUNT,
                    operator = ConditionOperator.LESS_THAN,
                    value = "10"
                )
            )
            actions = listOf(
                RuleAction(
                    field = TransactionField.CATEGORY,
                    actionType = ActionType.BLOCK,
                    value = ""
                )
            )
        },
        R.string.rules_preset_small_food to {
            ruleName = "Small Food Payments"
            conditions = mutableListOf(
                RuleCondition(
                    field = TransactionField.AMOUNT,
                    operator = ConditionOperator.LESS_THAN,
                    value = "200"
                ),
                // Expenses only, as RuleTemplateService's copy of this rule: a small income is not food.
                RuleCondition(
                    field = TransactionField.TYPE,
                    operator = ConditionOperator.EQUALS,
                    value = "EXPENSE"
                )
            )
            actions = listOf(
                RuleAction(
                    field = TransactionField.CATEGORY,
                    actionType = ActionType.SET,
                    value = "Food & Dining"
                )
            )
        },
        R.string.rules_preset_standardize_merchant to {
            ruleName = "Standardize Merchant Name"
            conditions = mutableListOf(
                RuleCondition(
                    field = TransactionField.MERCHANT,
                    operator = ConditionOperator.CONTAINS,
                    value = "AMZN"
                )
            )
            actions = listOf(
                RuleAction(
                    field = TransactionField.MERCHANT,
                    actionType = ActionType.SET,
                    value = "Amazon"
                )
            )
        },
        R.string.rules_preset_mark_income to {
            ruleName = "Mark Credits as Income"
            conditions = mutableListOf(
                RuleCondition(
                    field = TransactionField.SMS_TEXT,
                    operator = ConditionOperator.CONTAINS,
                    value = "credited"
                )
            )
            actions = listOf(
                RuleAction(
                    field = TransactionField.TYPE,
                    actionType = ActionType.SET,
                    value = "INCOME"
                )
            )
        },
        R.string.rules_preset_daily_investment to {
            ruleName = "Daily Investment"
            conditions = mutableListOf(
                RuleCondition(
                    field = TransactionField.TRANSACTION_TIME,
                    operator = ConditionOperator.GREATER_THAN_OR_EQUAL,
                    value = "09:00"
                ),
                RuleCondition(
                    field = TransactionField.TRANSACTION_TIME,
                    operator = ConditionOperator.LESS_THAN,
                    value = "09:30"
                )
            )
            actions = listOf(
                RuleAction(
                    field = TransactionField.CATEGORY,
                    actionType = ActionType.SET,
                    value = "Investments"
                )
            )
        }
    )

    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    val scrollState = rememberScrollState()

    // Validate: rule name + all conditions have values + all actions are valid
    val canSave = ruleName.isNotBlank() &&
        conditions.isNotEmpty() &&
        conditions.all { it.validate() } &&
        actions.isNotEmpty() &&
        actions.all { it.validate() }

    val saveRule: () -> Unit = {
        val areConditionsValid = conditions.isNotEmpty() &&
            conditions.all { it.validate() }
        val isActionValid = actions.isNotEmpty() && actions.all { it.validate() }
        val isValid = ruleName.isNotBlank() && areConditionsValid && isActionValid

        if (isValid) {
            val rule = TransactionRule(
                id = existingRule?.id ?: UUID.randomUUID().toString(),
                name = ruleName,
                description = description.takeIf { it.isNotBlank() },
                priority = existingRule?.priority ?: 100,
                conditions = conditions.toList(),
                actions = actions,
                isActive = existingRule?.isActive ?: true,
                isSystemTemplate = existingRule?.isSystemTemplate ?: false,
                createdAt = existingRule?.createdAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            onSaveRule(rule)
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            CustomTitleTopAppBar(
                revealAmountsAction = false, // shows no amounts
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(if (isEditing) R.string.rules_edit_title else R.string.rules_create_title),
                hasBackButton = true,
                navigationContent = {
                    TonalNavigationButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.rules_navigate_back)
                    )
                },
                hazeState = hazeState
            )
        }
    ) { paddingValues ->
        // Only the top inset is applied here: the form runs edge to edge so the
        // sticky Save bar can sit behind the navigation bar and pad itself.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical()
                    .imePadding()
                    .verticalScroll(
                        state = scrollState,
                        flingBehavior = rememberOverscrollFlingBehavior { scrollState }
                    )
                    .padding(
                        start = Dimensions.Padding.content,
                        end = Dimensions.Padding.content,
                        top = paddingValues.calculateTopPadding() + Dimensions.Padding.content,
                        bottom = Dimensions.Padding.content
                    ),
                verticalArrangement = Arrangement.spacedBy(Spacing.Layout.sectionGap)
            ) {
                // Quick presets
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.Layout.headerToContent)
                ) {
                    RuleSectionHeader(
                        title = stringResource(R.string.rules_quick_templates),
                        icon = Iconax.Magicpen
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        commonPresets.forEach { (label, action) ->
                            RuleSuggestionChip(
                                label = stringResource(label),
                                onClick = action,
                                onCard = false
                            )
                        }
                    }
                }

                // Rule name and description
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
                ) {
                    RuleTextField(
                        value = ruleName,
                        onValueChange = { ruleName = it },
                        label = stringResource(R.string.rules_name_label),
                        placeholder = stringResource(R.string.rules_name_placeholder),
                        leadingIcon = Iconax.Edit2,
                        onCard = false,
                        position = ListItemPosition.Top
                    )
                    RuleTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = stringResource(R.string.rules_description_label),
                        placeholder = stringResource(R.string.rules_description_placeholder),
                        leadingIcon = Iconax.DocumentText2,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 3,
                        onCard = false,
                        position = ListItemPosition.Bottom
                    )
                }

                // Conditions section (supports multiple)
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.Layout.headerToContent)
                ) {
                    RuleSectionHeader(
                        title = stringResource(R.string.rules_when),
                        icon = Iconax.Filter,
                        addLabel = stringResource(R.string.rules_add_condition),
                        onAdd = {
                            conditions = (conditions + RuleCondition(
                                field = TransactionField.AMOUNT,
                                operator = ConditionOperator.LESS_THAN,
                                value = ""
                            )).toMutableList()
                        }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.listGap)) {
                        // Display all conditions
                        conditions.forEachIndexed { index, condition ->
                            RuleBlock {
                                // Header with logical-operator toggle and delete button
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (index == 0) {
                                        Text(
                                            text = stringResource(R.string.rules_condition),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        LogicalOperatorToggle(
                                            selected = condition.logicalOperator,
                                            onSelect = { newOp ->
                                                conditions = conditions.toMutableList().apply {
                                                    set(index, condition.copy(logicalOperator = newOp))
                                                }
                                            }
                                        )
                                    }
                                    if (conditions.size > 1) {
                                        RuleRemoveButton(
                                            contentDescription = stringResource(R.string.rules_remove_condition),
                                            onClick = {
                                                conditions = conditions.toMutableList().apply { removeAt(index) }
                                            }
                                        )
                                    }
                                }

                                // Field, operator and value
                                ConditionFieldSelector(
                                    condition = condition,
                                    onConditionChange = { newCondition ->
                                        conditions = conditions.toMutableList().apply {
                                            set(index, newCondition)
                                        }
                                    },
                                    allAccounts = allAccounts
                                )
                            }
                        }
                    }
                }

                // Action section (supports multiple)
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.Layout.headerToContent)
                ) {
                    RuleSectionHeader(
                        title = stringResource(R.string.rules_then),
                        icon = Iconax.Magicpen,
                        // BLOCK drops the transaction, so it's terminal — no further
                        // actions can run alongside it. Hide "Add Action" while one exists.
                        addLabel = if (actions.none { it.actionType == ActionType.BLOCK }) {
                            stringResource(R.string.rules_add_action)
                        } else {
                            null
                        },
                        onAdd = {
                            actions = actions + RuleAction(
                                field = TransactionField.CATEGORY,
                                actionType = ActionType.SET,
                                value = ""
                            )
                        }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.listGap)) {
                        // Display all actions
                        actions.forEachIndexed { index, action ->
                            RuleBlock {
                                // Header with delete button
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (actions.size > 1) {
                                            stringResource(R.string.rules_action_numbered, index + 1)
                                        } else {
                                            stringResource(R.string.rules_action)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (actions.size > 1) {
                                        RuleRemoveButton(
                                            contentDescription = stringResource(R.string.rules_remove_action),
                                            onClick = {
                                                actions = actions.toMutableList().apply { removeAt(index) }
                                            }
                                        )
                                    }
                                }

                                // Per-action editor
                                ActionEditor(
                                    action = action,
                                    categories = categories,
                                    allAccounts = allAccounts,
                                    onActionChange = { updated ->
                                        // BLOCK is terminal — it drops the transaction, so the other
                                        // actions can't run. If the user switches to BLOCK while other
                                        // actions exist, confirm before discarding them (no silent
                                        // data loss); otherwise apply the change directly.
                                        if (updated.actionType == ActionType.BLOCK && actions.size > 1) {
                                            pendingBlockAction = updated
                                        } else {
                                            actions = actions.toMutableList().apply { set(index, updated) }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Preview
                if (canSave) {
                    RulePreviewCard(conditions = conditions, actions = actions, currency = baseCurrency)
                }

                // Room for the sticky Save bar.
                Spacer(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(Dimensions.Component.bottomBarHeight)
                )
            }

            // Sticky Save button
            AddSaveBar(
                enabled = canSave,
                isLoading = false,
                onClick = saveRule,
                label = stringResource(R.string.rules_save),
            )
        }
    }

    // Confirm before BLOCK discards the other (possibly filled-in) actions.
    if (pendingBlockAction != null) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.rules_block_confirm_title),
            message = stringResource(R.string.rules_block_confirm_body),
            confirmLabel = stringResource(R.string.rules_block_confirm_action),
            onConfirm = {
                actions = listOf(pendingBlockAction!!)
                pendingBlockAction = null
            },
            dismissLabel = stringResource(R.string.rules_cancel),
            onDismiss = { pendingBlockAction = null },
            icon = Iconax.Danger,
            destructive = true
        )
    }
}

/** The trash button in the corner of a condition or action block. */
@Composable
private fun RuleRemoveButton(
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(Dimensions.Component.minTouchTarget)
    ) {
        Icon(
            imageVector = Iconax.Trash,
            contentDescription = contentDescription,
            modifier = Modifier.size(Dimensions.Icon.inline),
            tint = MaterialTheme.colorScheme.error
        )
    }
}

/** A tappable suggestion (template, common merchant) that fills in the form. */
@Composable
internal fun RuleSuggestionChip(
    label: String,
    onClick: () -> Unit,
    onCard: Boolean
) {
    val scheme = MaterialTheme.colorScheme
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = if (onCard) scheme.surface else scheme.surfaceContainerLow,
            labelColor = scheme.onSurface
        ),
        border = null,
        shape = CircleShape
    )
}

/** The plain-language sentence a rule reads as ("When amount is less than 10, then …"). */
@Composable
private fun RulePreviewCard(
    conditions: List<RuleCondition>,
    actions: List<RuleAction>,
    currency: String
) {
    val scheme = MaterialTheme.colorScheme
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        tint = scheme.surfaceContainerHigh
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                text = stringResource(R.string.rules_preview_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface
            )
            Text(
                text = ruleSummarySentence(conditions, actions, currency),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

/** A rule's amount with its currency ("₹200"); rule text isn't the user's money, so it never hides. */
internal fun ruleAmountText(value: String, currency: String): String =
    value.trim().toBigDecimalOrNull()
        ?.let { com.pennywiseai.tracker.utils.CurrencyFormatter.formatCurrency(it, currency, maskIfHidden = false) }
        ?: value

/**
 * Callers must pass non-empty lists (a valid rule has both); an empty list cannot be reduced to a sentence.
 * An amount reads in [currency], the main currency (#421).
 */
@Composable
internal fun ruleSummarySentence(
    conditions: List<RuleCondition>,
    actions: List<RuleAction>,
    currency: String
): String = stringResource(
    R.string.rules_preview_sentence,
    // The same words as the Rules list's WHEN / THEN rows (RuleSummary.kt).
    ruleConditionsText(conditions, currency).orEmpty(),
    ruleActionsText(actions).orEmpty()
)

@Composable
private fun LogicalOperatorToggle(
    selected: LogicalOperator,
    onSelect: (LogicalOperator) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val options = listOf(LogicalOperator.AND, LogicalOperator.OR)
    SingleChoiceSegmentedButtonRow {
        options.forEachIndexed { index, op ->
            SegmentedButton(
                selected = selected == op,
                onClick = { onSelect(op) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                colors = pennyWiseSegmentedButtonColors(inactiveContainerColor = scheme.surface),
                label = {
                    Text(
                        text = stringResource(
                            if (op == LogicalOperator.AND) R.string.rules_logical_and else R.string.rules_logical_or
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            )
        }
    }
}

@StringRes
private fun actionTypeLabel(type: ActionType): Int = when (type) {
    ActionType.BLOCK -> R.string.rules_action_type_block
    ActionType.SET -> R.string.rules_action_type_set
    ActionType.APPEND -> R.string.rules_action_type_append
    ActionType.PREPEND -> R.string.rules_action_type_prepend
    ActionType.CLEAR -> R.string.rules_action_type_clear
    ActionType.ADD_TAG -> R.string.rules_action_type_add_tag
    ActionType.REMOVE_TAG -> R.string.rules_action_type_remove_tag
}

/**
 * A category value field with a "search categories" button that opens the
 * picker sheet. The text stays editable so a legacy category that no longer
 * exists can still be kept or corrected by hand. [onCard] picks the inset fill
 * for use inside a rule block.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RuleCategoryValueInput(
    value: String,
    categories: List<CategoryEntity>,
    label: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onCard: Boolean = false
) {
    var showCategoryPicker by remember { mutableStateOf(false) }

    // Picked from the real categories, not typed, so a rule can't name one that doesn't
    // exist (#1791). A rule saved with a category since deleted still shows that name.
    Box {
        RuleTextField(
            value = if (value.isBlank()) "" else categoryLabel(value),
            onValueChange = {},
            readOnly = true,
            label = label,
            placeholder = placeholder,
            trailingIcon = {
                Icon(
                    imageVector = Iconax.Search,
                    contentDescription = null
                )
            },
            onCard = onCard
        )
        // A read-only field swallows taps, so the whole field opens the picker from above it.
        val openLabel = stringResource(R.string.category_picker_search_action)
        Box(
            Modifier
                .matchParentSize()
                .clickable(role = Role.Button, onClickLabel = openLabel) { showCategoryPicker = true }
        )
    }

    if (showCategoryPicker) {
        QuickCategoryPickerSheet(
            currentCategory = value,
            categories = categories,
            title = stringResource(R.string.category_picker_select_title),
            onCategorySelected = { selected ->
                onValueChange(selected)
                showCategoryPicker = false
            },
            onDismiss = { showCategoryPicker = false }
        )
    }
}

/**
 * Joins condition phrases the way [com.pennywiseai.tracker.domain.service.RuleEngine] evaluates
 * them: left to right, no precedence. When the connector changes, what came before is
 * bracketed, so "A OR B AND C" reads "(A OR B) AND C".
 */
internal fun joinPreviewConditions(
    texts: List<String>,
    operators: List<LogicalOperator>,
    andFormat: String,
    orFormat: String
): String {
    var result = texts.first()
    for (i in 1 until texts.size) {
        if (i >= 2 && operators[i] != operators[i - 1]) result = "($result)"
        result = (if (operators[i] == LogicalOperator.OR) orFormat else andFormat).format(result, texts[i])
    }
    return result
}
