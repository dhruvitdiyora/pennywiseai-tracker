package com.pennywiseai.tracker.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import kotlinx.coroutines.launch

/*
 * Shared glass chrome — the Cashiro look for modal surfaces and small controls.
 * Matches Cashiro's modal surfaces: solid theme-role containers (a modal lives in
 * its own window, so Haze can't blur the page behind it), no rim, no sheen.
 */

/**
 * The one look every modal shares: sheets, dialogs and the legacy `glassDialog()`
 * all read their container from here, so a dialog opened over a sheet (or after
 * one) is the same material. Grouped rows inside (`surfaceContainerLow`) stand
 * out from it as cards do on the page.
 */
object PennyWiseModalDefaults {
    /** Container of every sheet and dialog: Cashiro's solid `surface`. */
    val containerColor: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surface

    /** Content colour on [containerColor]. */
    val contentColor: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onSurface

    /** Dialog corners. Sheets keep Material's expanded sheet shape. */
    val dialogShape: Shape
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.shapes.extraLarge
}

/**
 * The app's bottom sheet: a [ModalBottomSheet] with a solid [tint] container
 * (Cashiro uses `surface`) and the standard drag handle. No rim, no sheen.
 *
 * Parameters mirror [ModalBottomSheet]; prefer this over calling it directly.
 *
 * @param tint the container's theme role (Cashiro sheets use `surface`).
 * @param showDragHandle whether to draw the handle. The handle keeps the
 *   accessibility actions (dismiss / expand / collapse) Material's handle has.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PennyWiseBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    sheetGesturesEnabled: Boolean = true,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    tint: Color = PennyWiseModalDefaults.containerColor,
    contentColor: Color = PennyWiseModalDefaults.contentColor,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    showDragHandle: Boolean = true,
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    properties: ModalBottomSheetProperties = ModalBottomSheetProperties(),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        sheetGesturesEnabled = sheetGesturesEnabled,
        shape = shape,
        containerColor = tint,
        contentColor = contentColor,
        tonalElevation = 0.dp,
        scrimColor = scrimColor,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
        properties = properties,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(contentWindowInsets())
        ) {
            if (showDragHandle) {
                GlassSheetHandle(
                    sheetState = sheetState,
                    onDismissRequest = onDismissRequest,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
            content()
        }
    }
}

/** Material's drag handle, with the accessibility actions Material attaches to its own slot. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GlassSheetHandle(
    sheetState: SheetState,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val dismissLabel = stringResource(R.string.glass_sheet_dismiss)
    val expandLabel = stringResource(R.string.glass_sheet_expand)
    val collapseLabel = stringResource(R.string.glass_sheet_collapse)
    Box(
        modifier = modifier.semantics(mergeDescendants = true) {
            dismiss(dismissLabel) {
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    if (!sheetState.isVisible) onDismissRequest()
                }
                true
            }
            if (sheetState.currentValue == SheetValue.PartiallyExpanded) {
                expand(expandLabel) {
                    scope.launch { sheetState.expand() }
                    true
                }
            } else if (sheetState.hasPartiallyExpandedState) {
                collapse(collapseLabel) {
                    scope.launch { sheetState.partialExpand() }
                    true
                }
            }
        }
    ) {
        BottomSheetDefaults.DragHandle()
    }
}

/**
 * The app's alert dialog — the one standard for every confirm, delete or small
 * form dialog. Material's [AlertDialog] on the shared modal container
 * ([PennyWiseModalDefaults], the same material as [PennyWiseBottomSheet]; no rim,
 * no sheen). Same slots as [AlertDialog]. For Cashiro's split Cancel/Confirm
 * footer, put a [ConnectedButtonPair] in [confirmButton] and leave
 * [dismissButton] null — or use [PennyWiseConfirmDialog], which does that for you.
 *
 * Like sheets, dialogs get their own window, so they are solid rather than
 * blurred.
 */
@Composable
fun PennyWiseAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = PennyWiseModalDefaults.dialogShape,
    tint: Color = PennyWiseModalDefaults.containerColor,
    properties: DialogProperties = DialogProperties(),
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = tint,
        iconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        tonalElevation = Dimensions.Elevation.none,
        properties = properties,
    )
}

/**
 * The standard confirm dialog: title, optional message (or [content]) and Cashiro's
 * split [ConnectedButtonPair] footer. Pass [destructive] for delete / remove / reset,
 * which turns the confirm half `errorContainer`. The icon is decorative
 * (`onSurfaceVariant`); pass an Iconax glyph.
 *
 * ```
 * PennyWiseConfirmDialog(
 *     title = stringResource(R.string.delete_title),
 *     message = stringResource(R.string.delete_body),
 *     confirmLabel = stringResource(R.string.delete),
 *     onConfirm = onDelete,
 *     dismissLabel = stringResource(R.string.cancel),
 *     onDismiss = { show = false },
 *     destructive = true,
 * )
 * ```
 */
@Composable
fun PennyWiseConfirmDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    properties: DialogProperties = DialogProperties(),
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    PennyWiseAlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        icon = icon?.let { glyph -> { Icon(glyph, contentDescription = null) } },
        title = { Text(title) },
        text = if (message != null || content != null) {
            {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.smd)) {
                    message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    content?.invoke(this)
                }
            }
        } else {
            null
        },
        confirmButton = {
            ConnectedButtonPair(
                dismissLabel = dismissLabel,
                onDismiss = onDismiss,
                confirmLabel = confirmLabel,
                onConfirm = onConfirm,
                destructive = destructive,
                confirmEnabled = confirmEnabled,
            )
        },
        properties = properties,
    )
}

/**
 * Cashiro's dialog footer: two full-width buttons joined in the middle — pill
 * outer corners, near-square inner corners, a hairline gap. The dismiss half
 * is a quiet neutral tone that stands off the modal container; the confirm half
 * is `primary`, or `errorContainer` when [destructive].
 */
@Composable
fun ConnectedButtonPair(
    dismissLabel: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
) {
    val outer = Dimensions.Glass.connectedButtonOuterRadius
    val inner = Dimensions.CornerRadius.small
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimensions.Glass.connectedButtonGap),
    ) {
        Button(
            onClick = onDismiss,
            shape = RoundedCornerShape(
                topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner
            ),
            colors = ButtonDefaults.buttonColors(
                // Solid, so it reads on the `surface` modal container in every theme.
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = dismissLabel,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            shape = RoundedCornerShape(
                topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer
            ),
            colors = if (destructive) {
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            } else {
                ButtonDefaults.buttonColors()
            },
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = confirmLabel,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The app's one segmented control (Cashiro's `GenericTypeSwitcher`): a tonal track
 * with a sliding indicator under the selected option. Use for 2–4 mutually exclusive
 * views (Transaction / Subscription, All / You get / You owe / Settled).
 *
 * The indicator is always a step lighter than its track, never darker (#306): in dark
 * themes `surface` sits below the track's tone, so a `surface` indicator read as a
 * hole punched in the track. The selected label is bold with a check, so the choice
 * doesn't rest on the tonal step alone.
 *
 * Each option is a selectable tab for accessibility; the row mirrors in RTL.
 */
@Composable
fun PennyWiseSegmentedSwitcher(
    options: List<String>,
    selectedIndex: Int,
    onIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val trackShape = MaterialTheme.shapes.large
    val indicatorShape = MaterialTheme.shapes.medium
    val dark = scheme.surface.luminance() < 0.5f
    val trackColor = scheme.surfaceVariant.copy(alpha = Dimensions.Glass.fillAlphaControl)
    val indicatorColor = segmentedIndicatorColor(trackColor.compositeOver(scheme.background), scheme.onSurface, dark)

    BoxWithConstraints(
        modifier = modifier
            .height(Dimensions.Glass.switcherHeight)
            .clip(trackShape)
            .background(trackColor)
            .padding(Dimensions.Glass.switcherInset)
    ) {
        val segmentWidth = maxWidth / options.size
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex.coerceIn(0, options.lastIndex),
            animationSpec = tween(durationMillis = Dimensions.Animation.medium),
            label = "switcherIndicator",
        )
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .then(if (dark) Modifier else Modifier.shadow(2.dp, indicatorShape))
                .clip(indicatorShape)
                .background(indicatorColor)
        )
        Row(modifier = Modifier.fillMaxSize().selectableGroup()) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onIndexChange(index) },
                        )
                        .padding(horizontal = Spacing.xs),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Four or more segments are narrow: the pill alone marks the choice,
                    // and the label keeps the room the check would take (#406).
                    if (selected && options.size < 4) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = scheme.onSurface,
                            modifier = Modifier.padding(end = Spacing.xs).size(Dimensions.Icon.small),
                        )
                    }
                    // A long label in a narrow segment ("Owed to you" of four) steps its
                    // size down to fit rather than being cut to "Owed …" (#406).
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = PennyWiseText.autoSizeFloor,
                            maxFontSize = MaterialTheme.typography.labelLarge.fontSize,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * The selected segment's fill over a track of colour [track]: white in light themes (as
 * Cashiro), and in dark a step of [onSurface] over the track, so it is always lighter.
 */
internal fun segmentedIndicatorColor(track: Color, onSurface: Color, dark: Boolean): Color =
    if (dark) lerp(track, onSurface, SEGMENT_DARK_STEP) else Color.White

/** How far a dark theme's selected segment moves from its track toward the text colour. */
private const val SEGMENT_DARK_STEP = 0.22f
