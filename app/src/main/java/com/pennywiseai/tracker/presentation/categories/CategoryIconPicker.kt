package com.pennywiseai.tracker.presentation.categories

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.components.CATEGORY_ILLUSTRATION_FRACTION
import com.pennywiseai.tracker.ui.components.CategorySearchField
import com.pennywiseai.tracker.ui.components.CategoryTile
import com.pennywiseai.tracker.ui.components.IllustratedIcon
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.icons.CategoryIcons
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing

/** Smallest cell of the icon grid; the grid fits as many as the width allows. */
private val IconCellMinSize = 64.dp

/** Height share of the screen the picker grid may take. */
private const val PICKER_HEIGHT_FRACTION = 0.85f

/**
 * Cashiro-style icon picker: a glass sheet with a search pill over a grid of
 * the illustrated category icons, grouped into sections. [selectedKey] is the
 * current pick (null = automatic). [onPick] gets the chosen key, or null for
 * "Automatic" (the icon chosen from the category's name, [autoKey]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryIconPickerSheet(
    selectedKey: String?,
    autoKey: String,
    color: Color,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query) { CategoryIcons.search(query).toSet() }

    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(PICKER_HEIGHT_FRACTION)
                .padding(horizontal = Dimensions.Padding.content)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = stringResource(R.string.category_icons_choose),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            CategorySearchField(
                query = query,
                onQueryChange = { query = it },
                onClear = { query = "" },
                placeholder = stringResource(R.string.category_icons_search),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(IconCellMinSize),
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (query.isBlank()) {
                    item(key = "auto", span = { GridItemSpan(maxLineSpan) }) {
                        AutomaticIconRow(
                            autoKey = autoKey,
                            color = color,
                            selected = selectedKey == null,
                            onClick = { onPick(null) },
                        )
                    }
                }
                var any = false
                CategoryIcons.Section.entries.forEach { section ->
                    val keys = section.keys.filter { it in matches }
                    if (keys.isEmpty()) return@forEach
                    any = true
                    item(key = "header_${section.name}", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(section.label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Spacing.sm),
                        )
                    }
                    items(keys, key = { it }) { key ->
                        IconCell(
                            key = key,
                            color = color,
                            selected = key == selectedKey,
                            onClick = { onPick(key) },
                        )
                    }
                }
                if (!any) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(R.string.category_icons_empty, query),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
                        )
                    }
                }
            }
        }
    }
}

/** Words of an icon's key, as its spoken label ("travel transport fuel pump" → "fuel pump"). */
internal fun iconLabel(key: String): String {
    val prefix = CategoryIcons.Section.entries.flatMap { it.prefixes.toList() }.firstOrNull(key::startsWith).orEmpty()
    return key.removePrefix(prefix).replace('_', ' ')
}

@Composable
private fun IconCell(
    key: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val label = iconLabel(key)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .then(
                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier
            )
            .semantics { this.selected = selected }
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CategoryTile(color = color, size = IconCellMinSize) {
            IllustratedIcon(
                key = key,
                size = IconCellMinSize * CATEGORY_ILLUSTRATION_FRACTION,
                contentDescription = label,
            )
        }
    }
}

@Composable
private fun AutomaticIconRow(
    autoKey: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .then(
                if (selected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large)
                } else {
                    Modifier
                }
            )
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        CategoryTile(color = color, size = Dimensions.Icon.avatar) {
            IllustratedIcon(key = autoKey, size = Dimensions.Icon.avatar * CATEGORY_ILLUSTRATION_FRACTION)
        }
        Column {
            Text(
                text = stringResource(R.string.category_icons_auto),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.category_icons_auto_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
