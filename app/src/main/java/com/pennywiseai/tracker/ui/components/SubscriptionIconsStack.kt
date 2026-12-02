package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.core.graphics.toColorInt
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.ui.icons.BrandIcons
import com.pennywiseai.tracker.ui.icons.IconProvider
import com.pennywiseai.tracker.ui.icons.IconResource
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing

/**
 * How far each mark in an avatar stack sits from the last, as a share of its size.
 * Two-letter initials fill a mark, so any overlap cuts them ("C D H D" at 0.55, a
 * clipped second letter at 0.75). Marks sit side by side with a small gap (#426, #507).
 * Shared by Home's subscription and loan cards and the Loans header.
 */
internal const val AVATAR_STACK_STEP = 1.1f

/**
 * Brand marks side by side for a set of subscriptions — the "logo stack" on
 * Cashiro's subscriptions card, each ringed in [borderColor] (pass the colour
 * of the surface it sits on).
 *
 * Up to [maxIcons] brands are shown; anything beyond is folded into a "+N"
 * bubble at the end of the stack. Renders nothing for an empty list.
 *
 * The stack reserves its own full width, since the offset marks don't
 * contribute to a plain `Box`'s measured size.
 */
@Composable
fun SubscriptionIconsStack(
    subscriptions: List<SubscriptionEntity>,
    modifier: Modifier = Modifier,
    iconSize: Dp = Dimensions.Icon.list,
    maxIcons: Int = 4,
    borderColor: Color = MaterialTheme.colorScheme.surfaceContainerLow
) {
    if (subscriptions.isEmpty()) return

    val shown = subscriptions.take(maxIcons)
    val extraCount = subscriptions.size - shown.size
    val slots = shown.size + if (extraCount > 0) 1 else 0

    // Each mark gets a ring of surface colour, so its outer circle is a little
    // larger than the brand mark itself.
    val outerSize = iconSize + Spacing.xs
    val step = iconSize * AVATAR_STACK_STEP
    val totalWidth = outerSize + step * (slots - 1)

    Box(modifier = modifier.width(totalWidth)) {
        shown.forEachIndexed { index, subscription ->
            Box(
                modifier = Modifier
                    .offset(x = step * index)
                    .zIndex(index.toFloat())
                    .size(outerSize)
                    .background(borderColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                SubscriptionMark(merchantName = subscription.merchantName, size = iconSize)
            }
        }
        if (extraCount > 0) {
            Box(
                modifier = Modifier
                    .offset(x = step * shown.size)
                    .zIndex(shown.size.toFloat())
                    .size(outerSize)
                    .background(borderColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(iconSize)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+$extraCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/**
 * One round mark in the stack. A known brand shows its logo on its brand colour (or a
 * neutral disc); anything else gets an [IdentityAvatar] circle.
 */
@Composable
private fun SubscriptionMark(merchantName: String, size: Dp) {
    val icon = remember(merchantName) { IconProvider.getTransactionIcon(merchantName, null) }
    // Only a real logo: a category illustration would make every unbranded
    // subscription the same mark, so those take the name's initials.
    if (icon is IconResource.DrawableResource && icon.isBrand) {
        val brandColor = remember(merchantName) {
            BrandIcons.getBrandColor(merchantName)?.let { runCatching { Color(it.toColorInt()) }.getOrNull() }
        }
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(brandColor ?: MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(size * LOGO_INSET_FRACTION),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = icon.resId),
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        IdentityAvatar(name = merchantName, size = size, shape = CircleShape)
    }
}

/** Inset of a logo inside its disc, as a share of the disc. */
private const val LOGO_INSET_FRACTION = 0.18f
