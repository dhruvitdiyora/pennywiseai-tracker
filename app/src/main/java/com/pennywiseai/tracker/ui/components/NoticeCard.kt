package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.effects.LocalBlurEffects
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.warning
import dev.chrisbanes.haze.HazeState

/** What a [NoticeCard] is about; picks the tint of its icon tile. */
enum class NoticeTone {
    /** A suggestion or something new (`primary`). */
    Info,

    /** Something is degraded and the user can fix it (`warning`). */
    Warning,

    /** Something is broken or lost (`error`). */
    Error,

    /** Housekeeping with no urgency (`onSurfaceVariant`). */
    Neutral,
}

/** The ink a [tone]'s icon draws in on this scheme. */
fun ColorScheme.noticeToneColor(tone: NoticeTone): Color = when (tone) {
    NoticeTone.Info -> primary
    NoticeTone.Warning -> warning
    NoticeTone.Error -> error
    NoticeTone.Neutral -> onSurfaceVariant
}

/**
 * The one notice / alert card (Home's SMS access, tracking problem, payday, recurring
 * bills, period review, unsorted rows, and any banner like them): a glass card in the
 * standard `surfaceContainerLow`, a tinted [IconTile] lead, title and body, the main
 * action as a tonal button (a quieter text action beside it), and a rounded close.
 *
 * Only the icon tile carries the [tone]; the card itself stays neutral so a column of
 * notices doesn't turn into a wall of colour, and the text always reads at AA.
 *
 * @param icon an Iconax glyph (e.g. `Iconax.Messages`, `Iconax.Danger`, `Iconax.Calendar`).
 * @param onClick makes the whole card tappable (usually the same as [onAction]).
 * @param onDismiss shows the close button; pass [dismissContentDescription] with it.
 * @param secondaryActionLabel an optional quieter action before the main one.
 */
@Composable
fun NoticeCard(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    tone: NoticeTone = NoticeTone.Info,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    dismissContentDescription: String? = null,
    onClick: (() -> Unit)? = null,
    blurEffects: Boolean = LocalBlurEffects.current,
    hazeState: HazeState? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.noticeToneColor(tone)
    val surface = scheme.surfaceContainerLow
    val hasActions = (actionLabel != null && onAction != null) ||
        (secondaryActionLabel != null && onSecondaryAction != null)

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        blurEffects = blurEffects,
        hazeState = hazeState,
        tint = surface,
        contentPadding = Spacing.none,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(
                start = Spacing.md,
                top = Spacing.md,
                end = if (onDismiss != null) Spacing.xs else Spacing.md,
                bottom = if (hasActions) Spacing.none else Spacing.md,
            ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
            verticalAlignment = Alignment.Top,
        ) {
            IconTile(
                icon = icon,
                containerColor = ink.copy(alpha = Dimensions.Alpha.tonalIconContainer).compositeOver(surface),
                contentColor = ink,
                size = Dimensions.Icon.list,
                glyphSize = Dimensions.Icon.inline,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = Spacing.xxs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                )
                if (body != null) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(Dimensions.Component.minTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = dismissContentDescription,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(Dimensions.Icon.inline),
                    )
                }
            }
        }
        if (hasActions) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // The card's own padding: a filled action mustn't sit on the card's corner.
                    .padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.smd),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    TextButton(onClick = onSecondaryAction, shapes = ButtonDefaults.shapes()) {
                        Text(secondaryActionLabel)
                    }
                }
                if (actionLabel != null && onAction != null) {
                    // The main action is a tonal button, so it reads as the thing to
                    // tap rather than bare text; a secondary one stays text.
                    FilledTonalButton(onClick = onAction, shapes = ButtonDefaults.shapes()) {
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}
