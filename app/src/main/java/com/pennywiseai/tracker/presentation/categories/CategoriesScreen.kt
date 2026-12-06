package com.pennywiseai.tracker.presentation.categories

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.repository.CategoryDeletionImpact
import com.pennywiseai.tracker.ui.components.CategoryAvatar
import com.pennywiseai.tracker.ui.components.CategoryEditDialog
import com.pennywiseai.tracker.ui.components.CategoryGlyph
import com.pennywiseai.tracker.ui.components.CategorySearchField
import com.pennywiseai.tracker.ui.components.ConnectedButtonPair
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.PennyWiseAlertDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.QuickCategoryPickerSheet
import com.pennywiseai.tracker.ui.components.SubtitleTag
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.pennyWiseFabContainerColor
import com.pennywiseai.tracker.ui.components.pennyWiseFabContentColor
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.components.rememberLegibleCategoryTint
import com.pennywiseai.tracker.ui.effects.endFade
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.Eye
import com.pennywiseai.tracker.ui.icons.iconax.EyeSlash
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Search
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.readableOn
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    onNavigateBack: () -> Unit,
    viewModel: CategoriesViewModel = hiltViewModel()
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val filteredCategories by viewModel.filteredCategories.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val showAddEditDialog by viewModel.showAddEditDialog.collectAsStateWithLifecycle()
    val editingCategory by viewModel.editingCategory.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val saveError by viewModel.saveError.collectAsStateWithLifecycle()
    val categoryDeletion by viewModel.categoryDeletion.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Show snackbar messages
    val snackbarText = snackbarMessage?.asString()
    LaunchedEffect(snackbarMessage) {
        snackbarText?.let {
            scope.launch {
                snackbarHostState.showSnackbar(it)
                viewModel.clearSnackbarMessage()
            }
        }
    }

    // One card per top-level category with its sub-categories (#374) as chips,
    // split into the expense and income sections.
    val groups = remember(categories, filteredCategories) {
        groupCategoriesForDisplay(categories, filteredCategories)
    }
    val expenseGroups = groups.filter { !it.parent.isIncome }
    val incomeGroups = groups.filter { it.parent.isIncome }
    val expenseTitle = stringResource(R.string.categories_expense_section)
    val incomeTitle = stringResource(R.string.categories_income_section)

    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    val lazyListState = rememberLazyListState()
    // The add button carries its label only while the list is at the top.
    val fabExpanded by remember { derivedStateOf { lazyListState.firstVisibleItemIndex == 0 } }
    val fabVisible by rememberFabStackVisible(lazyListState, overRows = false)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            CustomTitleTopAppBar(
                revealAmountsAction = false, // shows no amounts
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(R.string.categories_title),
                hasBackButton = true,
                navigationContent = {
                    TonalNavigationButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.categories_back)
                    )
                },
                hazeState = hazeState
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            // Shown only at the end of the list, where its bottom padding leaves room,
            // so it never rests on a row's amount or control.
            AnimatedVisibility(
                visible = fabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.showAddDialog() },
                    expanded = fabExpanded,
                    icon = {
                        // While the label is showing it already names the action.
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = if (fabExpanded) null else stringResource(R.string.categories_add)
                        )
                    },
                    text = { Text(stringResource(R.string.categories_add)) },
                    shape = if (fabExpanded) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.large,
                    containerColor = pennyWiseFabContainerColor,
                    contentColor = pennyWiseFabContentColor
                )
            }
        }
    ) { paddingValues ->
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background)
                .overScrollVertical(),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.content,
                end = Dimensions.Padding.content,
                top = Dimensions.Padding.content + paddingValues.calculateTopPadding(),
                bottom = Dimensions.Component.fabScrollClearance
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            flingBehavior = rememberOverscrollFlingBehavior { lazyListState }
        ) {
            item {
                CategorySearchField(
                    query = searchQuery,
                    onQueryChange = viewModel::updateSearchQuery,
                    onClear = viewModel::clearSearchQuery,
                )
            }

            if (searchQuery.isNotBlank() && filteredCategories.isEmpty()) {
                item {
                    PennyWiseEmptyState(
                        icon = Iconax.Search,
                        headline = stringResource(R.string.category_search_no_results_title),
                        description = stringResource(R.string.category_search_no_results_description),
                    )
                }
            }

            categorySection(
                title = expenseTitle,
                groups = expenseGroups,
                onEdit = viewModel::showEditDialog,
                onDelete = viewModel::requestCategoryDeletion,
                onToggleHidden = { viewModel.toggleCategoryHidden(it.id) },
            )
            categorySection(
                title = incomeTitle,
                groups = incomeGroups,
                onEdit = viewModel::showEditDialog,
                onDelete = viewModel::requestCategoryDeletion,
                onToggleHidden = { viewModel.toggleCategoryHidden(it.id) },
            )
        }
    }

    // Add/Edit Dialog
    if (showAddEditDialog) {
        CategoryEditDialog(
            category = editingCategory,
            // A built-in keeps its type and stays top-level; only name/colour/icon change.
            lockType = editingCategory?.isSystem == true,
            parentOptions = if (editingCategory?.isSystem == true) emptyList() else categories,
            onDismiss = { viewModel.hideDialog() },
            onSave = { name, color, isIncome, icon, parentId ->
                viewModel.saveCategory(name, color, isIncome, icon, parentId)
            },
            onDelete = editingCategory?.let { cat ->
                {
                    viewModel.hideDialog()
                    viewModel.requestCategoryDeletion(cat)
                }
            },
            saveError = saveError?.asString()
        )
    }

    val deletionCategory = categoryDeletion.category
    val deletionImpact = categoryDeletion.impact
    if (deletionCategory != null && !categoryDeletion.showReplacementPicker) {
        CategoryDeletionDialog(
            category = deletionCategory,
            impact = deletionImpact,
            isLoading = categoryDeletion.isLoading,
            isApplying = categoryDeletion.isApplying,
            onDismiss = viewModel::dismissCategoryDeletion,
            onDeleteUnused = { viewModel.confirmCategoryDeletion() },
            onChooseReplacement = viewModel::showReplacementPicker,
        )
    }

    if (deletionCategory != null && categoryDeletion.showReplacementPicker) {
        val replacementCategories = categories.filter {
            it.id != deletionCategory.id && it.isIncome == deletionCategory.isIncome
        }
        QuickCategoryPickerSheet(
            currentCategory = deletionCategory.name,
            categories = replacementCategories,
            title = stringResource(R.string.category_delete_replacement_title),
            searchPlaceholder = stringResource(R.string.category_delete_replacement_search),
            onCategorySelected = { selectedName ->
                replacementCategories.firstOrNull { it.name == selectedName }?.let {
                    viewModel.confirmCategoryDeletion(it)
                }
            },
            onDismiss = viewModel::hideReplacementPicker,
        )
    }
}

/** A titled run of category cards (the expense or the income section). */
private fun LazyListScope.categorySection(
    title: String,
    groups: List<CategoryGroup>,
    onEdit: (CategoryEntity) -> Unit,
    onDelete: (CategoryEntity) -> Unit,
    onToggleHidden: (CategoryEntity) -> Unit,
) {
    if (groups.isEmpty()) return
    item(key = "section-$title") {
        SectionHeaderV2(title = title)
    }
    items(
        items = groups,
        key = { it.parent.id }
    ) { group ->
        SwipeableCategoryItem(
            group = group,
            onEdit = onEdit,
            onDelete = onDelete,
            onToggleHidden = onToggleHidden,
        )
    }
}

@Composable
internal fun CategoryDeletionDialog(
    category: CategoryEntity,
    impact: CategoryDeletionImpact?,
    isLoading: Boolean,
    isApplying: Boolean,
    onDismiss: () -> Unit,
    onDeleteUnused: () -> Unit,
    onChooseReplacement: () -> Unit,
) {
    PennyWiseAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Iconax.Trash, contentDescription = null) },
        title = {
            Text(stringResource(R.string.category_delete_title, category.name))
        },
        text = {
            when {
                isLoading -> Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(Dimensions.Icon.medium))
                    Text(stringResource(R.string.category_delete_checking))
                }

                impact == null -> Text(stringResource(R.string.category_delete_check_failed))

                !impact.hasReferences -> Text(stringResource(R.string.category_delete_unused_body))

                else -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        pluralStringResource(
                            R.plurals.category_delete_used_count,
                            impact.totalReferences,
                            impact.totalReferences,
                        )
                    )
                    CategoryDeletionImpactSummary(impact)
                    Text(
                        text = stringResource(R.string.category_delete_replacement_requirement),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            if (isLoading || impact == null) {
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.category_delete_cancel))
                }
            } else {
                ConnectedButtonPair(
                    dismissLabel = stringResource(R.string.category_delete_cancel),
                    onDismiss = onDismiss,
                    confirmLabel = stringResource(
                        if (impact.hasReferences) R.string.category_delete_choose_replacement else R.string.category_delete_confirm
                    ),
                    onConfirm = if (impact.hasReferences) onChooseReplacement else onDeleteUnused,
                    // Choosing a replacement is the next step, not the delete itself.
                    destructive = !impact.hasReferences,
                    confirmEnabled = !isApplying
                )
            }
        },
    )
}

@Composable
private fun CategoryDeletionImpactSummary(impact: CategoryDeletionImpact) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (impact.transactionCount > 0) {
            Text(
                pluralStringResource(
                    R.plurals.category_delete_transactions,
                    impact.transactionCount,
                    impact.transactionCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (impact.transactionSplitCount > 0) {
            Text(
                pluralStringResource(
                    R.plurals.category_delete_transaction_splits,
                    impact.transactionSplitCount,
                    impact.transactionSplitCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (impact.subscriptionCount > 0) {
            Text(
                pluralStringResource(
                    R.plurals.category_delete_subscriptions,
                    impact.subscriptionCount,
                    impact.subscriptionCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (impact.recurringTransactionCount > 0) {
            Text(
                pluralStringResource(
                    R.plurals.category_delete_recurring,
                    impact.recurringTransactionCount,
                    impact.recurringTransactionCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (impact.merchantMappingCount > 0) {
            Text(
                pluralStringResource(
                    R.plurals.category_delete_merchant_mappings,
                    impact.merchantMappingCount,
                    impact.merchantMappingCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val ruleCount = impact.ruleConditionCount + impact.ruleActionCount
        if (ruleCount > 0) {
            Text(
                pluralStringResource(R.plurals.category_delete_rules, ruleCount, ruleCount),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (impact.activeBudgetCategoryCount > 0) {
            Text(
                pluralStringResource(
                    R.plurals.category_delete_budgets,
                    impact.activeBudgetCategoryCount,
                    impact.activeBudgetCategoryCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/**
 * A category card that swipes away to start the delete flow. The swipe never
 * removes the row itself: the impact dialog decides, and the repository-backed
 * list drops it only after the confirmed atomic operation succeeds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableCategoryItem(
    group: CategoryGroup,
    onEdit: (CategoryEntity) -> Unit,
    onDelete: (CategoryEntity) -> Unit,
    onToggleHidden: (CategoryEntity) -> Unit,
) {
    val category = group.parent
    // Only EndToStart has an anchor, and only for non-system categories, so any dismiss is a delete.
    // Not rememberSaveable: a restored row must start at rest, or onDismiss re-fires.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val dismissState = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    val scope = rememberCoroutineScope()
    // M3 re-runs onDismiss whenever the lambda changes while dismissed, so keep it stable.
    val currentOnDelete by rememberUpdatedState({ onDelete(category) })
    val onDismiss = remember {
        { _: SwipeToDismissBoxValue ->
            currentOnDelete()
            // Keep the row in place while impact is reviewed.
            scope.launch { dismissState.reset() }
            Unit
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        onDismiss = onDismiss,
        backgroundContent = {
            if (!category.isSystem) {
                val color by animateColorAsState(
                    when (dismissState.targetValue) {
                        SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.error
                        else -> Color.Transparent
                    },
                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "background color"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(color, shape = MaterialTheme.shapes.extraLarge)
                        .padding(horizontal = Dimensions.Padding.content),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                        Icon(
                            imageVector = Iconax.Trash,
                            contentDescription = stringResource(R.string.categories_action_delete),
                            tint = MaterialTheme.colorScheme.onError
                        )
                    }
                }
            }
        },
        content = {
            CategoryGroupCard(
                group = group,
                onEdit = onEdit,
                onToggleHidden = onToggleHidden,
            )
        },
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = !category.isSystem
    )
}

/**
 * Cashiro's category card: a tinted rounded-square avatar, the name and a
 * quiet subtitle, with the sub-categories (#374) as a scrolling row of chips
 * underneath. The hide / unhide toggle (#736) stays on every card, system
 * defaults included.
 */
@Composable
private fun CategoryGroupCard(
    group: CategoryGroup,
    onEdit: (CategoryEntity) -> Unit,
    onToggleHidden: (CategoryEntity) -> Unit,
) {
    val category = group.parent
    val children = group.children
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        // Built-ins can be renamed too (#875); their type stays locked.
        onClick = { onEdit(category) },
        contentPadding = Spacing.none
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = Dimensions.Padding.content,
                    top = Dimensions.Padding.content,
                    end = Spacing.sm,
                    bottom = if (children.isEmpty()) Dimensions.Padding.content else Spacing.sm
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The avatar dims for a hidden category so it reads as "tucked away".
                CategoryAvatar(
                    category = category,
                    size = Dimensions.Icon.avatarLarge,
                    modifier = Modifier.alpha(if (category.isHidden) HIDDEN_AVATAR_ALPHA else 1f)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    Text(
                        text = categoryLabel(category.name),
                        style = MaterialTheme.typography.titleMedium,
                        // A hidden category steps back (still AA) beside the visible ones.
                        color = if (category.isHidden) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // Hidden is the state worth flagging; "System" on most rows was noise
                    // (a system category simply has no swipe-to-delete).
                    if (category.isHidden || children.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            if (category.isHidden) {
                                SubtitleTag(
                                    text = stringResource(R.string.categories_hidden_badge),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (children.isNotEmpty()) {
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.categories_subcategory_count,
                                        children.size,
                                        children.size
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Hide / unhide toggle — available for every category, including
            // system defaults (the whole point of #736).
            IconButton(onClick = { onToggleHidden(category) }) {
                Icon(
                    imageVector = if (category.isHidden) Iconax.EyeSlash else Iconax.Eye,
                    contentDescription = stringResource(
                        if (category.isHidden) R.string.categories_show_category else R.string.categories_hide_category
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Dimensions.Icon.inline)
                )
            }
        }

        if (children.isNotEmpty()) {
            val chipsState = rememberLazyListState()
            LazyRow(
                state = chipsState,
                // Chips running past the edge fade out, so the row reads as scrollable.
                modifier = Modifier
                    .fillMaxWidth()
                    .endFade(Spacing.xl, enabled = chipsState.canScrollForward),
                contentPadding = PaddingValues(
                    start = Dimensions.Padding.content,
                    end = Dimensions.Padding.content,
                    bottom = Dimensions.Padding.content
                ),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                items(items = children, key = { it.id }) { child ->
                    SubCategoryChip(
                        category = child,
                        onEdit = { onEdit(child) },
                        onToggleHidden = { onToggleHidden(child) }
                    )
                }
            }
        }
    }
}

/**
 * A sub-category as a tinted pill. Tapping it opens a small menu: edit (user
 * categories only, which is also the way to delete one) and hide / unhide.
 */
@Composable
private fun SubCategoryChip(
    category: CategoryEntity,
    onEdit: (() -> Unit)?,
    onToggleHidden: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val tint = rememberLegibleCategoryTint(category)

    Box {
        Surface(
            onClick = { menuOpen = true },
            shape = CircleShape,
            color = tint.container
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Spacing.smd, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Only the glyph dims for a hidden subcategory; the label keeps its contrast.
                Box(Modifier.alpha(if (category.isHidden) Dimensions.Alpha.medium else 1f)) {
                    CategoryGlyph(category = category, size = Dimensions.Icon.small, tint = tint.glyph)
                }
                Text(
                    text = categoryLabel(category.name),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        PennyWiseDropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false }
        ) {
            if (onEdit != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.categories_action_edit)) },
                    onClick = {
                        menuOpen = false
                        onEdit()
                    }
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (category.isHidden) R.string.categories_show_category else R.string.categories_hide_category
                        )
                    )
                },
                onClick = {
                    menuOpen = false
                    onToggleHidden()
                }
            )
        }
    }
}

/** A hidden category's avatar: clearly dimmer than the medium alpha it had. */
private const val HIDDEN_AVATAR_ALPHA = 0.38f

/**
 * A hidden category's name: [ink] faded toward the [card], but never under 4.5:1 there.
 * A flat 55% fade fell to 2.5:1 in Rosé Pine light; this keeps the dimming wherever the
 * ink has contrast to spare and stops at the text floor.
 */
internal fun hiddenCategoryInk(ink: Color, card: Color): Color =
    ink.copy(alpha = Dimensions.Alpha.medium).compositeOver(card).readableOn(listOf(card))
