package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.ui.icons.CategoryMapping
import com.pennywiseai.tracker.ui.icons.iconax.CloseCircle
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.theme.Dimensions

// Shared by the Categories screen and the quick category picker, which the
// SMS receiver also opens, so these live in ui rather than in the feature.

/**
 * A category's colour as drawn on the card: the container wash and the glyph
 * on top of it. Category colours are swatches, not text colours — the default
 * black "Transportation" vanishes on a dark card and a pale user colour on a
 * light one — so the colour is first nudged to read against the card, and the
 * glyph again against its own wash.
 */
internal class CategoryTint(val container: Color, val glyph: Color)

@Composable
internal fun rememberLegibleCategoryTint(category: CategoryEntity): CategoryTint {
    val scheme = MaterialTheme.colorScheme
    val card = scheme.surfaceContainerLow
    val onSurface = scheme.onSurface
    val raw = CategoryMapping.colorFor(category.name, category.color).withVisibleChroma()
    return remember(raw, card, onSurface) {
        val legible = raw.legibleOn(card, towards = onSurface)
        val container = legible.copy(alpha = TINTED_CONTAINER_ALPHA)
        CategoryTint(
            container = container,
            glyph = legible.legibleOn(container.compositeOver(card), towards = onSurface),
        )
    }
}

/** The category's glyph in a rounded square of its own colour, as in Cashiro. */
@Composable
internal fun CategoryAvatar(
    category: CategoryEntity,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val tint = rememberLegibleCategoryTint(category)
    Box(
        modifier = modifier
            .size(size)
            .clip(MaterialTheme.shapes.large)
            .background(tint.container),
        contentAlignment = Alignment.Center
    ) {
        CategoryGlyph(category = category, size = Dimensions.Icon.medium, tint = tint.glyph)
    }
}

/**
 * The user's emoji (#760) when one is set, else the category's built-in icon
 * in its own colour. Emoji can't be tinted, so the surrounding container
 * carries the colour.
 */
@Composable
internal fun CategoryGlyph(
    category: CategoryEntity,
    size: Dp,
    tint: Color,
) {
    val emoji = category.icon?.takeIf { it.isNotBlank() }
    if (emoji != null) {
        EmojiGlyph(emoji = emoji, box = size)
    } else {
        CategoryIcon(category = category.name, size = size, tint = tint)
    }
}

/**
 * Cashiro's search pill: a fully rounded, borderless field on the card
 * surface with a centred, italic prompt.
 */
@Composable
internal fun CategorySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.category_search_placeholder),
) {
    val focusManager = LocalFocusManager.current
    val scheme = MaterialTheme.colorScheme
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = {
            Text(
                text = placeholder,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.SemiBold,
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Iconax.CloseCircle,
                        contentDescription = stringResource(R.string.category_search_clear),
                    )
                }
            }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = scheme.surfaceContainerLow,
            unfocusedContainerColor = scheme.surfaceContainerLow,
            disabledContainerColor = scheme.surfaceContainerLow,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            focusedPlaceholderColor = scheme.onSurfaceVariant,
            unfocusedPlaceholderColor = scheme.onSurfaceVariant,
        ),
    )
}
