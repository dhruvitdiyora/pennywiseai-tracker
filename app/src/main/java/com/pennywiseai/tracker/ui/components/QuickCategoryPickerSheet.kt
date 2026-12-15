package com.pennywiseai.tracker.ui.components

import com.pennywiseai.tracker.ui.icons.iconax.MessageQuestion
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.EyeSlash
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing

internal fun filterCategoriesForQuery(
    categories: List<CategoryEntity>,
    query: String
): List<CategoryEntity> {
    val normalizedQuery = query.trim()
    return if (normalizedQuery.isEmpty()) {
        categories
    } else {
        categories.filter { it.name.contains(normalizedQuery, ignoreCase = true) }
    }
}

/**
 * Modal bottom-sheet picker for changing a transaction's category. Used both
 * from the transactions list (long-press / overflow) and from the txn-alert
 * notification's "More categories…" action (#303). Shared so the in-app and
 * notification flows present identical UI.
 *
 * @param currentCategory The transaction's current category name — gets a
 *  check-mark and bold weight so the user sees what they're overriding.
 * @param categories Flat, already-ordered list of selectable categories.
 * @param onCategorySelected Fired with the chosen category name; caller is
 *  responsible for persisting and dismissing.
 * @param onDismiss Called when the user dismisses the sheet without picking.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCategoryPickerSheet(
    currentCategory: String,
    categories: List<CategoryEntity>,
    onCategorySelected: (String) -> Unit,
    onDismiss: () -> Unit,
    // Optional inline tagging (notification "More…" flow, #696). When
    // [onTagsChanged] is non-null a Tags section is shown above the category
    // list; each add/remove commits immediately, so the user can tag without
    // also picking a category. In-app call sites omit these and see no change.
    tagSuggestions: List<String> = emptyList(),
    initialTags: List<String> = emptyList(),
    onTagsChanged: ((List<String>) -> Unit)? = null,
    title: String? = null,
    searchPlaceholder: String? = null,
    // Notification picker only: a "2 of 3" beside the title while walking the
    // recap's unsorted rows, and a "Not an expense" row that drops the
    // transaction from totals ([onExclude] persists and dismisses).
    progress: String? = null,
    // Walk only: a "Skip" beside [progress] that moves on, leaving this one unsorted (#1557).
    onSkip: (() -> Unit)? = null,
    // Notification picker only: which transaction this is ("Merchant · JD21"),
    // in place of the generic title — from the recap there's no alert beside it.
    subject: String? = null,
    // Notification picker only: opens the transaction's detail (date, account, the SMS) from the subject.
    onOpenSubject: (() -> Unit)? = null,
    excludeLabel: String? = null,
    onExclude: (() -> Unit)? = null,
    // Category names by recent use, most first: a "Most used" section above "All" (#1058).
    mostUsed: List<String> = emptyList(),
    // When set, an "Add category" row leads the list and, while searching, a
    // "Create '<query>'" row follows the matches. Gets the name to pre-fill (#1058).
    onAddCategory: ((name: String) -> Unit)? = null,
    // In-app picker: a "Not a category?" row for a loan, transfer or split, which no
    // category fits. Shown while searching too, so typing "loan" still finds it.
    onWhatWasThis: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    val resolvedTitle = title ?: stringResource(R.string.quick_category_title)
    val resolvedSearchPlaceholder = searchPlaceholder
        ?: stringResource(R.string.category_picker_search_placeholder)
    // Matches the shown (maybe translated) name as well as the stored one (#1058).
    val labels = categories.associate { it.id to categoryLabel(it.name) }
    val filteredCategories = remember(categories, searchQuery, labels) {
        categories.matching(searchQuery) { labels[it.id] ?: it.name }
    }
    val topCategories = if (searchQuery.isBlank()) categories.mostUsed(mostUsed) else emptyList()

    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        if (onTagsChanged != null) {
            var tags by remember(initialTags) { mutableStateOf(initialTags) }
            TagInputField(
                selectedTags = tags,
                allTags = tagSuggestions,
                onAddTag = { name ->
                    if (name !in tags) {
                        tags = tags + name
                        onTagsChanged(tags)
                    }
                },
                onRemoveTag = { name ->
                    tags = tags - name
                    onTagsChanged(tags)
                },
                modifier = Modifier.padding(
                    start = Dimensions.Padding.dialog,
                    end = Dimensions.Padding.dialog,
                    bottom = Spacing.sm
                ),
                fieldColors = tonalTextFieldColors(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
            HorizontalDivider(
                modifier = Modifier.padding(
                    horizontal = Dimensions.Padding.dialog,
                    vertical = Spacing.xs
                )
            )
        }
        // Cashiro's picker, in the account sheet's family: a headline, the
        // pill search field from Categories, then grouped tonal rows with each
        // category's tinted avatar.
        // The notification walk-through: the subject opens the transaction's detail (#1628).
        val openLabel = stringResource(R.string.quick_category_open_transaction)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(
                    start = Dimensions.Padding.dialog,
                    end = Dimensions.Padding.dialog,
                    bottom = Spacing.md
                )
                .then(if (onOpenSubject != null) Modifier.clickable(onClickLabel = openLabel, onClick = onOpenSubject) else Modifier)
        ) {
            Text(
                text = subject ?: resolvedTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (onOpenSubject != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = Spacing.sm).size(Dimensions.Icon.inline)
                )
            }
        }
        CategorySearchField(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            onClear = { searchQuery = "" },
            placeholder = resolvedSearchPlaceholder,
            modifier = Modifier.padding(horizontal = Dimensions.Padding.dialog)
        )
        if (progress != null || onSkip != null) {
            // The walk's "2 of 3", with Skip at its end (#1786): it moves on, leaving this one unsorted.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimensions.Padding.dialog, vertical = Spacing.xs)
            ) {
                Text(
                    text = progress.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (onSkip != null) {
                    TextButton(onClick = onSkip, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.quick_category_skip))
                    }
                }
            }
        }
        // LazyColumn so long category lists stay reachable when the sheet is
        // fully expanded; a plain Column would render items past the screen
        // bottom unscrollable.
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.dialog,
                end = Dimensions.Padding.dialog,
                top = Spacing.md,
                bottom = Dimensions.Padding.dialog
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
        ) {
            if (onExclude != null && excludeLabel != null) {
                item(key = "exclude") {
                    ActionRow(Iconax.EyeSlash, excludeLabel, MaterialTheme.colorScheme.onSurfaceVariant, onExclude)
                    HorizontalDivider(modifier = Modifier.padding(horizontal = Dimensions.Padding.content))
                }
            }
            if (onWhatWasThis != null) {
                item(key = "not-a-category") {
                    ActionRow(
                        Iconax.MessageQuestion,
                        stringResource(R.string.category_picker_not_a_category),
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        onWhatWasThis,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = Dimensions.Padding.content))
                }
            }
            // Reachable without scrolling past sub-categories (#584, #835).
            if (onAddCategory != null && searchQuery.isBlank()) {
                item(key = "add-category") {
                    GroupedRow(
                        position = ListItemPosition.Single,
                        onClick = { onAddCategory("") },
                        modifier = Modifier.padding(bottom = Spacing.sm)
                    ) {
                        IconTile(
                            icon = Icons.Rounded.Add,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            size = Dimensions.Icon.avatar
                        )
                        Text(
                            text = stringResource(R.string.txn_detail_add_category),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            if (topCategories.isNotEmpty()) {
                item(key = "most-used") { CategoryPickerLabel(stringResource(R.string.category_picker_most_used)) }
                itemsIndexed(topCategories, key = { _, category -> "top-${category.id}" }) { index, category ->
                    CategoryPickerRow(
                        category = category,
                        selected = currentCategory == category.name,
                        position = ListItemPosition.from(index, topCategories.size),
                        indent = false,
                        modifier = Modifier.animateItem(),
                        onClick = { onCategorySelected(category.name) }
                    )
                }
                item(key = "all") { CategoryPickerLabel(stringResource(R.string.category_picker_all)) }
            }
            // Matches are a flat list; the parent indent only reads in the full list.
            itemsIndexed(filteredCategories, key = { _, category -> category.id }) { index, category ->
                CategoryPickerRow(
                    category = category,
                    selected = currentCategory == category.name,
                    position = ListItemPosition.from(index, filteredCategories.size),
                    indent = searchQuery.isBlank(),
                    modifier = Modifier.animateItem(),
                    onClick = { onCategorySelected(category.name) }
                )
            }
            if (onAddCategory != null && searchQuery.isNotBlank()) {
                item(key = "create") {
                    val name = searchQuery.trim()
                    GroupedRow(
                        position = ListItemPosition.Single,
                        onClick = { onAddCategory(name) },
                        modifier = Modifier.padding(top = Spacing.sm)
                    ) {
                        IconTile(
                            icon = Icons.Rounded.Add,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            size = Dimensions.Icon.avatar
                        )
                        Text(
                            text = stringResource(R.string.category_picker_create, name),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            if (filteredCategories.isEmpty() && (onAddCategory == null || searchQuery.isBlank())) {
                item {
                    Text(
                        text = stringResource(
                            if (searchQuery.isBlank()) {
                                R.string.category_picker_empty
                            } else {
                                R.string.category_picker_no_results
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Spacing.lg)
                    )
                }
            }
        }
    }
}

/**
 * One category in the picker: its tinted avatar and name on a grouped tonal
 * row. The current category takes the selected (primary container) fill and
 * a check, as in the account sheet. Sub-categories indent under their parent
 * (#374).
 */
@Composable
private fun CategoryPickerRow(
    category: CategoryEntity,
    selected: Boolean,
    position: ListItemPosition,
    indent: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface
    GroupedRow(
        position = position,
        onClick = onClick,
        containerColor = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
        contentPadding = PaddingValues(
            start = Spacing.md + if (indent && category.parentId != null) Spacing.lg else Spacing.none,
            end = Spacing.md,
            top = Spacing.sm,
            bottom = Spacing.sm
        ),
        modifier = modifier.semantics { this.selected = selected }
    ) {
        CategoryAvatar(category = category, size = Dimensions.Icon.avatar)
        Text(
            text = categoryLabel(category.name),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = contentColor
            )
        }
    }
}

/**
 * Convenience overload for call sites that already have a TransactionEntity
 * in hand (e.g. TransactionsScreen). Delegates to the form above using the
 * transaction's current category.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCategoryPickerSheet(
    transaction: TransactionEntity,
    categories: List<CategoryEntity>,
    onCategorySelected: (String) -> Unit,
    onDismiss: () -> Unit,
    mostUsed: List<String> = emptyList(),
    onWhatWasThis: (() -> Unit)? = null,
) = QuickCategoryPickerSheet(
    currentCategory = transaction.category,
    categories = categories,
    onCategorySelected = onCategorySelected,
    onDismiss = onDismiss,
    mostUsed = mostUsed,
    onWhatWasThis = onWhatWasThis
)

/** The categories whose shown (maybe translated) name or stored name contains [query] (#1058). */
fun List<CategoryEntity>.matching(query: String, label: (CategoryEntity) -> String): List<CategoryEntity> {
    val q = query.trim()
    if (q.isEmpty()) return this
    return filter { label(it).contains(q, ignoreCase = true) || it.name.contains(q, ignoreCase = true) }
}

/** Up to [limit] of these categories, in the order of [usage] (names, most used first) (#1058). */
fun List<CategoryEntity>.mostUsed(usage: List<String>, limit: Int = 8): List<CategoryEntity> {
    val byName = associateBy { it.name }
    return usage.mapNotNull { byName[it] }.take(limit)
}

/** A small section label ("Most used", "All") inside the picker. */
@Composable
private fun CategoryPickerLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs)
            .semantics { heading() }
    )
}

@Composable
private fun ActionRow(icon: ImageVector, text: String, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Dimensions.Padding.content, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color)
        Text(text = text, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}
