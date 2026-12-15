package com.pennywiseai.tracker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.components.cards.glassSurface
import com.pennywiseai.tracker.ui.effects.LocalBlurEffects
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import dev.chrisbanes.haze.HazeState

/** One button of a [SelectionActionBar]: a glyph with its word under it. */
internal class SelectionAction(
    val icon: ImageVector,
    val label: String,
    /** Deletes or removes: drawn in the error colour. */
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * What can be done with the picked rows, as a glass bar where the nav bar sits (pair it with
 * [HideNavBar]). Every action is one tap and says its name; the rarer ones are in [more]'s menu.
 * Meant for a Scaffold's `bottomBar`, so its list and snackbars stay above it.
 */
@Composable
internal fun SelectionActionBar(
    visible: Boolean,
    actions: List<SelectionAction>,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    /** The More menu's items; call `close` when one is picked. */
    more: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val shape = RoundedCornerShape(Dimensions.Glass.heroRadius)
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically { it / 2 } + fadeIn(),
        exit = slideOutVertically { it / 2 } + fadeOut(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = Dimensions.Padding.content, vertical = Spacing.sm)
                .shadow(Dimensions.Elevation.bottomBar, shape)
                .glassSurface(
                    shape = shape,
                    blurEffects = LocalBlurEffects.current,
                    hazeState = hazeState,
                    // A step above the rows it floats over, picked ones included.
                    tint = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
                .padding(Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            actions.forEach { action ->
                SelectionButton(
                    icon = action.icon,
                    label = action.label,
                    color = if (action.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    onClick = action.onClick,
                    modifier = Modifier.weight(1f),
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                var open by remember { mutableStateOf(false) }
                SelectionButton(
                    icon = Icons.Rounded.MoreHoriz,
                    label = stringResource(R.string.group_detail_more),
                    color = MaterialTheme.colorScheme.onSurface,
                    onClick = { open = true },
                    modifier = Modifier.fillMaxWidth(),
                )
                PennyWiseDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    more { open = false }
                }
            }
        }
    }
}

@Composable
private fun SelectionButton(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = MaterialTheme.typography.labelMedium
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = Dimensions.Component.minTouchTarget)
            .padding(horizontal = Spacing.xxs, vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(Dimensions.Icon.medium))
        Text(
            text = label,
            style = style,
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = iconLabelAutoSize(style),
        )
    }
}

/**
 * The word under an icon in a row of equal places: it shrinks to its place before it's cut
 * or broken mid-word. The floor is the drawn size, so a large font has room to come down to
 * it; the icon above and the whole word for TalkBack stay.
 */
@Composable
internal fun iconLabelAutoSize(style: TextStyle): TextAutoSize = TextAutoSize.StepBased(
    minFontSize = PennyWiseText.autoSizeFloor / LocalDensity.current.fontScale.coerceAtLeast(1f),
    maxFontSize = style.fontSize,
)
