package com.pennywiseai.tracker.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.ui.icons.BrandIcons
import com.pennywiseai.tracker.ui.icons.CategoryMapping
import com.pennywiseai.tracker.ui.icons.IconProvider
import com.pennywiseai.tracker.ui.icons.IconResource
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.isValidCategoryOverride
import com.pennywiseai.tracker.ui.theme.GRAPHIC_CONTRAST
import com.pennywiseai.tracker.ui.theme.bestInk
import com.pennywiseai.tracker.ui.theme.inkOnWash
import com.pennywiseai.tracker.ui.theme.neutralSurfaces
import com.pennywiseai.tracker.ui.theme.readableOn

@Composable
internal fun BrandLogo(
    @DrawableRes resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.extraSmall,
) {
    val painter = painterResource(resId)
    val intrinsicSize = painter.intrinsicSize
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            // Fit the drawable before clipping so rectangular logos get rounded corners too.
            modifier = Modifier
                .aspectRatio(intrinsicSize.width / intrinsicSize.height)
                .clip(shape),
        )
    }
}

/**
 * A merchant's avatar. A recognised brand shows its logo on the brand-coloured
 * cookie; anything else shows its category's illustrated icon (or the user's
 * emoji) on the shared [CategoryTile] — the same circle and tonal wash the
 * Categories screen uses, in both themes. A merchant that would only get the
 * catch-all "Others" glyph shows its initials ([IdentityAvatar]) instead.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BrandIcon(
    merchantName: String,
    category: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    showBackground: Boolean = true
) {
    val iconResource = IconProvider.getTransactionIcon(merchantName, category)

    if (iconResource is IconResource.DrawableResource && iconResource.isBrand) {
        val backgroundColor = BrandIcons.getBrandColor(merchantName)?.let { Color(it.toColorInt()) }
            ?: MaterialTheme.colorScheme.surfaceVariant
        Box(
            modifier = modifier
                .size(size)
                .then(
                    if (showBackground) {
                        Modifier
                            .clip(MaterialShapes.Cookie9Sided.toShape())
                            .background(backgroundColor)
                            .padding(size * BRAND_LOGO_INSET)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = iconResource.resId),
                contentDescription = merchantName,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    // No logo and only the catch-all "Others" glyph: every such merchant would
    // look the same, so show the merchant's initials on its identity colour.
    if (showBackground && merchantName.isNotBlank() &&
        IconProvider.isGenericTransactionIcon(merchantName, category)
    ) {
        IdentityAvatar(name = merchantName, modifier = modifier, size = size)
        return
    }

    val tint = when (iconResource) {
        is IconResource.DrawableResource -> iconResource.categoryTint ?: MaterialTheme.colorScheme.primary
        is IconResource.VectorIcon -> iconResource.tint
        is IconResource.Emoji -> iconResource.tint
    }
    val glyphSize = if (showBackground) size * CATEGORY_ILLUSTRATION_FRACTION else size
    val glyph: @Composable (Color) -> Unit = { glyphColor ->
        when (iconResource) {
            is IconResource.DrawableResource -> Image(
                painter = painterResource(id = iconResource.resId),
                contentDescription = merchantName,
                modifier = Modifier.size(glyphSize)
            )
            is IconResource.VectorIcon -> Icon(
                imageVector = iconResource.icon,
                contentDescription = merchantName,
                tint = glyphColor,
                modifier = Modifier.size(glyphSize)
            )
            is IconResource.Emoji -> EmojiGlyph(iconResource.emoji, glyphSize)
        }
    }
    if (showBackground) {
        CategoryTile(color = tint, size = size, modifier = modifier, content = glyph)
    } else {
        Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) { glyph(tint) }
    }
}

/**
 * The name to look an account's logo up by. Accounts are often named without the
 * word "Bank" ("Shopping Axis"), which the logo keys need ("axis bank"), so such
 * a name also tries "<name> Bank"; otherwise it is [bankName] unchanged. Only for
 * accounts: a merchant called "Axis" is not the bank.
 */
fun accountBrandName(bankName: String): String {
    if (bankName.isBlank() || BrandIcons.getIconResource(bankName) != null) return bankName
    if (bankName.contains("bank", ignoreCase = true)) return bankName
    val withBank = "$bankName Bank"
    return if (BrandIcons.getIconResource(withBank) != null) withBank else bankName
}

/** Inset of a brand logo inside its cookie, as a share of the avatar size (8dp at 40dp). */
private const val BRAND_LOGO_INSET = 0.2f

/** Share of the bank's brand colour mixed into an account card's surface. */
private const val ACCOUNT_BRAND_WASH = 0.2f

/**
 * [base] (a card surface) washed with [merchantName]'s brand colour, as
 * Cashiro tints each account card with its bank. Unknown brands return [base]
 * unchanged, so the card stays neutral rather than guessing a colour.
 */
fun accountBrandTint(merchantName: String, base: Color): Color {
    val hex = BrandIcons.getBrandColor(merchantName) ?: return base
    val brand = runCatching { Color(hex.toColorInt()) }.getOrNull() ?: return base
    return androidx.compose.ui.graphics.lerp(base, brand, ACCOUNT_BRAND_WASH)
}

/**
 * A category's icon at [size]: the user's emoji (#760) when set, else its
 * illustrated icon — picked by the user, the built-in's, or chosen from the
 * category name ([CategoryMapping.iconKeyFor]). Bare, with no tile; wrap it in
 * a [CategoryTile] for an avatar. [tint] is kept for existing callers and is
 * no longer used: the illustrations carry their own colour.
 */
@Composable
fun CategoryIcon(
    category: String,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    @Suppress("UNUSED_PARAMETER") tint: Color? = null,
    // Kept for callers placing the icon on a wash of its colour; the illustrated icon carries its own ink.
    @Suppress("UNUSED_PARAMETER") washAlpha: Float? = null,
    // True beside a label that already names the category, so TalkBack says it once.
    decorative: Boolean = false,
    // The category's own picked icon, when the caller holds its row; otherwise read from the mirror.
    icon: ImageVector? = null
) {
    if (icon == null) CategoryMapping.emojiFor(category)?.let { emoji ->
        // TalkBack says the category's name, like the icon below, not the emoji's.
        val label = if (decorative) null else categoryLabel(category)
        Box(
            modifier = modifier.size(size).clearAndSetSemantics { label?.let { contentDescription = it } },
            contentAlignment = Alignment.Center
        ) {
            EmojiGlyph(emoji, size * 0.8f)
        }
        return
    }
    Image(
        painter = painterResource(CategoryMapping.iconResFor(category)),
        contentDescription = if (decorative) null else categoryLabel(category),
        modifier = modifier.size(size)
    )
}

/**
 * An emoji drawn at a font size that fills [box] like a glyph would (#760).
 * [decorative]: silent for TalkBack, beside a label that already names it.
 */
@Composable
fun EmojiGlyph(emoji: String, box: Dp, decorative: Boolean = false) {
    val fontSize = with(LocalDensity.current) { box.toSp() }
    Text(
        text = emoji,
        modifier = if (decorative) Modifier.clearAndSetSemantics {} else Modifier,
        fontSize = fontSize,
        lineHeight = fontSize,
        maxLines = 1,
        softWrap = false,
        textAlign = TextAlign.Center
    )
}

/**
 * Extension to convert hex string to Color Int
 */
private fun String.toColorInt(): Int {
    // Remove # if present and parse hex
    val hex = this.removePrefix("#")
    return android.graphics.Color.parseColor("#$hex")
}
