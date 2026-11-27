package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.Image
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.ui.icons.CategoryIcons
import com.pennywiseai.tracker.ui.icons.categoryColor
import com.pennywiseai.tracker.ui.icons.iconax.CloseCircle
import com.pennywiseai.tracker.ui.icons.iconax.Iconax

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
internal fun rememberLegibleCategoryTint(category: CategoryEntity): CategoryTint =
    rememberLegibleCategoryTint(categoryColor(category.name, category.color))

/** [rememberLegibleCategoryTint] for a colour already resolved, e.g. an `IconResource` tint. */
@Composable
internal fun rememberLegibleCategoryTint(
    color: Color,
    background: Color = MaterialTheme.colorScheme.surfaceContainerLow,
): CategoryTint {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val raw = color.withVisibleChroma()
    return remember(raw, background, onSurface) {
        val legible = raw.legibleOn(background, towards = onSurface)
        val container = legible.copy(alpha = TINTED_CONTAINER_ALPHA)
        CategoryTint(
            container = container,
            glyph = legible.legibleOn(container.compositeOver(background), towards = onSurface),
        )
    }
}

/** Share of a category tile the illustration (or emoji) fills. */
internal const val CATEGORY_ILLUSTRATION_FRACTION = 0.62f

/**
 * The one category tile every fallback avatar uses (Categories, pickers,
 * transaction rows through [BrandIcon]): a circle washed with the category's
 * own colour, in both themes — never a solid fill with a white glyph.
 * [content] receives the glyph colour, for the rare vector glyph; illustrated
 * icons and emoji ignore it.
 */
@Composable
internal fun CategoryTile(
    color: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable (glyph: Color) -> Unit,
) {
    val tint = rememberLegibleCategoryTint(color, background)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(tint.container),
        contentAlignment = Alignment.Center
    ) {
        content(tint.glyph)
    }
}

/** The category's illustrated icon (or emoji) on its [CategoryTile]. */
@Composable
internal fun CategoryAvatar(
    category: CategoryEntity,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    CategoryTile(color = categoryColor(category.name, category.color), size = size, modifier = modifier) { glyph ->
        CategoryGlyph(category = category, size = size * CATEGORY_ILLUSTRATION_FRACTION, tint = glyph)
    }
}

/**
 * The user's emoji (#760) when one is set, else the category's illustrated
 * icon: the one the user picked, the built-in's, or one chosen from the name
 * ([CategoryIcons.keyFor]). [tint] is unused by both and kept for callers.
 */
@Composable
internal fun CategoryGlyph(
    category: CategoryEntity,
    size: Dp,
    @Suppress("UNUSED_PARAMETER") tint: Color,
) {
    val emoji = CategoryIcons.emojiOf(category.icon)
    if (emoji != null) {
        EmojiGlyph(emoji = emoji, box = size)
    } else {
        IllustratedIcon(key = CategoryIcons.keyFor(category), size = size)
    }
}

/** One illustrated icon by key; decorative (the category name sits beside it). */
@Composable
fun IllustratedIcon(
    key: String,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val res = CategoryIcons.resourceOf(key) ?: CategoryIcons.all.getValue(CategoryIcons.neutralKeys.first())
    Image(
        painter = painterResource(res),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
    )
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
