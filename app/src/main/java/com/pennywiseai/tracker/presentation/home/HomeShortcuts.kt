package com.pennywiseai.tracker.presentation.home

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.preferences.HomeShortcut
import com.pennywiseai.tracker.ui.components.cards.glassSurface
import com.pennywiseai.tracker.ui.effects.LocalBlurEffects
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.Diagram
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.MedalStar
import com.pennywiseai.tracker.ui.icons.iconax.Messages
import com.pennywiseai.tracker.ui.icons.iconax.ReceiptItem
import com.pennywiseai.tracker.ui.icons.iconax.Repeat
import com.pennywiseai.tracker.ui.icons.iconax.Search
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing

/**
 * Home's shortcut row (upstream #1370): the user's picks from Edit home, each a glass
 * tile with an Iconsax glyph and its label under it, in this fork's Cashiro look.
 * Unsorted carries its count and is left out while there's nothing to sort. A long
 * press anywhere on the row opens Edit home, to change them.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeShortcuts(
    shortcuts: List<HomeShortcut>,
    unsortedCount: Int,
    onOpen: (HomeShortcut) -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Always four columns, so the tiles keep their size and place with fewer picks.
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        shortcuts.forEach { shortcut ->
            val label = stringResource(shortcut.labelRes())
            val badge = unsortedCount.takeIf { shortcut == HomeShortcut.UNSORTED && it > 0 }
            Shortcut(
                label = label,
                description = badge?.let { pluralStringResource(R.plurals.home_shortcut_unsorted_badge, it, it) } ?: label,
                icon = shortcut.icon(),
                badge = badge,
                onClick = { onOpen(shortcut) },
                onLongClick = onEdit,
            )
        }
        repeat(HOME_SHORTCUT_COLUMNS - shortcuts.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** Columns in the row; [com.pennywiseai.tracker.data.preferences.HomeShortcutLayout.MAX] fills them. */
private const val HOME_SHORTCUT_COLUMNS = 4

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.Shortcut(
    label: String,
    description: String,
    icon: ImageVector,
    badge: Int?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val tileShape = MaterialTheme.shapes.large
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = stringResource(R.string.home_edit_title),
            )
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
            }
            .padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        BadgedBox(
            badge = {
                if (badge != null) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Text(if (badge > 99) "99+" else badge.toString())
                    }
                }
            },
        ) {
            Box(
                modifier = Modifier
                    .size(Dimensions.Component.shortcutTile)
                    .glassSurface(shape = tileShape, blurEffects = LocalBlurEffects.current),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(Dimensions.Icon.medium),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            // Two lines, so a large font or a long translation wraps instead of cutting off.
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A shortcut's Iconsax glyph, matching the glyph its screen uses elsewhere in the app. */
private fun HomeShortcut.icon(): ImageVector = when (this) {
    HomeShortcut.UNSORTED -> Iconax.Category2
    HomeShortcut.SEARCH -> Iconax.Search
    HomeShortcut.BILLS -> Iconax.ReceiptItem
    HomeShortcut.CALENDAR -> Iconax.Calendar
    HomeShortcut.ACCOUNTS -> Iconax.Wallet3
    HomeShortcut.BUDGETS -> Iconax.WalletMoney
    HomeShortcut.GOALS -> Iconax.MedalStar
    HomeShortcut.REVIEW -> Iconax.Diagram
    HomeShortcut.RECURRING -> Iconax.Repeat
    HomeShortcut.CHECKUP -> Iconax.Messages
}

@StringRes
internal fun HomeShortcut.labelRes(): Int = when (this) {
    HomeShortcut.UNSORTED -> R.string.home_shortcut_unsorted
    HomeShortcut.SEARCH -> R.string.txn_list_search
    HomeShortcut.BILLS -> R.string.plan_bills
    HomeShortcut.CALENDAR -> R.string.home_shortcut_calendar
    HomeShortcut.ACCOUNTS -> R.string.manage_accounts_title
    HomeShortcut.BUDGETS -> R.string.budgets_title
    HomeShortcut.GOALS -> R.string.goals_section_title
    HomeShortcut.REVIEW -> R.string.review_title
    HomeShortcut.RECURRING -> R.string.recurring_title
    HomeShortcut.CHECKUP -> R.string.home_shortcut_checkup
}
