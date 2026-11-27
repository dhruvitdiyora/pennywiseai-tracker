package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing

/**
 * A category's icon and name in one line: its illustrated icon (or the user's
 * emoji) followed by the name. Used in dropdowns, pickers and detail rows.
 */
@Composable
fun CategoryChip(
    category: CategoryEntity,
    modifier: Modifier = Modifier,
    showText: Boolean = true
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Box(modifier = Modifier.padding(end = if (showText) Spacing.xs else Spacing.none)) {
            CategoryGlyph(category = category, size = Dimensions.Icon.inline, tint = Color.Unspecified)
        }
        if (showText) {
            Text(
                text = categoryLabel(category.name),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * A simple colored dot indicator for a category.
 */
@Composable
fun CategoryDot(
    color: String,
    modifier: Modifier = Modifier,
    size: Int = 8
) {
    val fallback = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .size(size.dp)
            .background(
                color = parseColor(color, fallback),
                shape = CircleShape
            )
    )
}

/**
 * [CategoryChip] by name when no entity is at hand: the category's icon
 * (picked from the name) and its label. [categoryColor] is kept for callers.
 */
@Composable
fun CategoryChip(
    categoryName: String,
    @Suppress("UNUSED_PARAMETER") categoryColor: String,
    modifier: Modifier = Modifier,
    showText: Boolean = true
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        CategoryIcon(
            category = categoryName,
            size = Dimensions.Icon.inline,
            modifier = Modifier.padding(end = if (showText) Spacing.xs else Spacing.none)
        )
        if (showText) {
            Text(
                text = categoryLabel(categoryName),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Helper function to parse color string to Compose Color.
 * Handles hex colors like "#FF0000" or "FF0000".
 */
private fun parseColor(colorString: String, fallback: Color): Color {
    return try {
        val cleanColor = if (colorString.startsWith("#")) colorString else "#$colorString"
        Color(android.graphics.Color.parseColor(cleanColor))
    } catch (e: Exception) {
        fallback
    }
}
