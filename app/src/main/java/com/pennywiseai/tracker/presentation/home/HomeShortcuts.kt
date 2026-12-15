package com.pennywiseai.tracker.presentation.home

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.preferences.HomeShortcut
import com.pennywiseai.tracker.data.preferences.HomeShortcutLayout
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.iconLabelAutoSize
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
import com.pennywiseai.tracker.ui.theme.amber_dark
import com.pennywiseai.tracker.ui.theme.amber_light
import com.pennywiseai.tracker.ui.theme.blue_dark
import com.pennywiseai.tracker.ui.theme.blue_light
import com.pennywiseai.tracker.ui.theme.cyan_dark
import com.pennywiseai.tracker.ui.theme.cyan_light
import com.pennywiseai.tracker.ui.theme.green_dark
import com.pennywiseai.tracker.ui.theme.green_light
import com.pennywiseai.tracker.ui.theme.indigo_dark
import com.pennywiseai.tracker.ui.theme.indigo_light
import com.pennywiseai.tracker.ui.theme.orange_dark
import com.pennywiseai.tracker.ui.theme.orange_light
import com.pennywiseai.tracker.ui.theme.pink_dark
import com.pennywiseai.tracker.ui.theme.pink_light
import com.pennywiseai.tracker.ui.theme.purple_dark
import com.pennywiseai.tracker.ui.theme.purple_light
import com.pennywiseai.tracker.ui.theme.teal_dark
import com.pennywiseai.tracker.ui.theme.teal_light
import com.pennywiseai.tracker.ui.theme.yellow_dark
import com.pennywiseai.tracker.ui.theme.yellow_light
import kotlin.math.abs

/** A change to the saved row, applied to what is stored, so two quick edits can't undo each other. */
internal typealias ShortcutEdit = (List<HomeShortcut>) -> List<HomeShortcut>

/**
 * Home's shortcut row (upstream #1370), changed right where it is. A free place shows a
 * faint "+". A long press starts editing: each tile gets a minus badge and drags left or
 * right, until Done or Back. A full row swaps one tile for another through Change.
 * Unsorted keeps its place at zero, dimmed with a check mark, so the row doesn't jump.
 *
 * [alwaysEditing] is Edit home's copy of the row, which has no Done.
 */
@Composable
internal fun HomeShortcuts(
    shortcuts: List<HomeShortcut>,
    unsortedCount: Int,
    onOpen: (HomeShortcut) -> Unit,
    onEdit: (ShortcutEdit) -> Unit,
    modifier: Modifier = Modifier,
    alwaysEditing: Boolean = false,
) {
    var editingHere by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val editing = alwaysEditing || editingHere
    val haptics = LocalHapticFeedback.current
    BackHandler(enabled = editingHere) { editingHere = false }

    // A working copy, so a drag shows at once; saves landing mid-drag wait for the drop.
    var items by remember { mutableStateOf(shortcuts) }
    var dragged by remember { mutableStateOf<HomeShortcut?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shortcuts) { if (dragged == null) items = shortcuts }
    val saved by rememberUpdatedState(shortcuts)

    var rowWidth by remember { mutableIntStateOf(0) }
    val gapPx = with(LocalDensity.current) { Spacing.sm.toPx() }
    val step = (rowWidth + gapPx) / HomeShortcutLayout.MAX
    val towardsEnd = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1

    Column(modifier = modifier.fillMaxWidth()) {
        // Always four columns, so the tiles keep their size and place with fewer picks.
        Row(
            modifier = Modifier.fillMaxWidth().onSizeChanged { rowWidth = it.width },
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            items.forEach { shortcut ->
                key(shortcut) {
                    val isDragged = dragged == shortcut
                    val currentStep by rememberUpdatedState(step)
                    val currentDirection by rememberUpdatedState(towardsEnd)
                    ShortcutTile(
                        shortcut = shortcut,
                        unsortedCount = unsortedCount,
                        editing = editing,
                        onClick = { if (!editing) onOpen(shortcut) },
                        onLongClick = {
                            if (!editing) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                editingHere = true
                            }
                        },
                        onRemove = { onEdit { it - shortcut } },
                        onMove = { by -> onEdit { HomeShortcutLayout.move(it, shortcut, by) } },
                        canMoveBack = items.first() != shortcut,
                        canMoveOn = items.last() != shortcut,
                        modifier = Modifier
                            .weight(1f)
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer { translationX = if (isDragged) dragOffset else 0f }
                            .then(
                                if (!editing) Modifier else Modifier.pointerInput(Unit) {
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            if (dragged == null) {
                                                dragged = shortcut
                                                dragOffset = 0f
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        },
                                        onDragEnd = {
                                            if (dragged == shortcut) {
                                                // The order on screen; a tile removed meanwhile stays removed.
                                                val order = items
                                                onEdit { now -> order.filter { it in now } + (now - order.toSet()) }
                                                dragged = null
                                                dragOffset = 0f
                                            }
                                        },
                                        onDragCancel = {
                                            if (dragged == shortcut) {
                                                items = saved
                                                dragged = null
                                                dragOffset = 0f
                                            }
                                        },
                                    ) { change, amount ->
                                        if (dragged != shortcut || currentStep <= 0f) return@detectHorizontalDragGestures
                                        change.consume()
                                        dragOffset += amount
                                        // Past a neighbour's middle they swap; a fast flick can cross several.
                                        while (abs(dragOffset) > currentStep / 2) {
                                            val by = if (dragOffset > 0) currentDirection else -currentDirection
                                            val moved = HomeShortcutLayout.move(items, shortcut, by)
                                            if (moved == items) break
                                            items = moved
                                            dragOffset -= if (dragOffset > 0) currentStep else -currentStep
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            ),
                    )
                }
            }
            if (items.size < HomeShortcutLayout.MAX) {
                AddTile(onClick = { picking = true }, modifier = Modifier.weight(1f))
                repeat(HomeShortcutLayout.MAX - 1 - items.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (editing) {
            Row(modifier = Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (items.size >= HomeShortcutLayout.MAX) {
                    TextButton(onClick = { picking = true }) { Text(stringResource(R.string.batch_edit_pick)) }
                }
                if (editingHere) {
                    TextButton(onClick = { editingHere = false }) { Text(stringResource(R.string.settings_action_done)) }
                }
            }
        }
    }

    if (picking) {
        ShortcutPickerSheet(
            shortcuts = shortcuts,
            onAdd = { picked -> onEdit { HomeShortcutLayout.add(it, picked) } },
            onReplace = { old, new -> onEdit { HomeShortcutLayout.replace(it, old, new) } },
            onDismiss = { picking = false },
        )
    }
}

/** The shortcuts not in the row, as tiles. One tap adds; with a full row the next tap says which one goes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortcutPickerSheet(
    shortcuts: List<HomeShortcut>,
    onAdd: (HomeShortcut) -> Unit,
    onReplace: (old: HomeShortcut, new: HomeShortcut) -> Unit,
    onDismiss: () -> Unit,
) {
    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        // Straight to its full height: half open hides the last row of tiles.
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        ShortcutPicker(
            shortcuts = shortcuts,
            onAdd = { onAdd(it); onDismiss() },
            onReplace = { old, new -> onReplace(old, new); onDismiss() },
        )
    }
}

@Composable
private fun ShortcutPicker(
    shortcuts: List<HomeShortcut>,
    onAdd: (HomeShortcut) -> Unit,
    onReplace: (old: HomeShortcut, new: HomeShortcut) -> Unit,
) {
    var incoming by rememberSaveable { mutableStateOf<HomeShortcut?>(null) }
    val replacing = incoming
    val offered = if (replacing != null) shortcuts else HomeShortcut.entries - shortcuts.toSet()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimensions.Padding.content)
            .padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = if (replacing != null) {
                stringResource(R.string.home_shortcut_replace_title, stringResource(replacing.labelRes()))
            } else {
                stringResource(R.string.home_shortcut_add_title)
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        offered.chunked(HomeShortcutLayout.MAX).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                row.forEach { shortcut ->
                    ShortcutTile(
                        shortcut = shortcut,
                        // The count belongs on Home; here Unsorted is just a choice.
                        unsortedCount = null,
                        onClick = {
                            when {
                                replacing != null -> onReplace(shortcut, replacing)
                                shortcuts.size >= HomeShortcutLayout.MAX -> incoming = shortcut
                                else -> onAdd(shortcut)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(HomeShortcutLayout.MAX - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutTile(
    shortcut: HomeShortcut,
    /** Null where the count says nothing (the picker). */
    unsortedCount: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    editing: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onRemove: () -> Unit = {},
    onMove: (Int) -> Unit = {},
    canMoveBack: Boolean = false,
    canMoveOn: Boolean = false,
) {
    val label = stringResource(shortcut.labelRes())
    val count = unsortedCount.takeIf { shortcut == HomeShortcut.UNSORTED }
    val nothingToSort = count == 0
    val description = when {
        count == null || editing -> label
        nothingToSort -> "$label, ${stringResource(R.string.home_shortcut_nothing_to_sort)}"
        else -> pluralStringResource(R.plurals.home_shortcut_unsorted_badge, count, count)
    }
    val moveLeft = stringResource(R.string.home_shortcut_move_left)
    val moveRight = stringResource(R.string.home_shortcut_move_right)
    val remove = stringResource(R.string.batch_edit_tags_remove)
    val tint = shortcut.tint()
    ShortcutColumn(
        label = label,
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .then(
                if (editing) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onLongClickLabel = stringResource(R.string.home_shortcut_edit).takeIf { onLongClick != null },
                    )
                }
            )
            .clearAndSetSemantics {
                contentDescription = description
                if (editing) {
                    customActions = listOfNotNull(
                        CustomAccessibilityAction(moveLeft) { onMove(-1); true }.takeIf { canMoveBack },
                        CustomAccessibilityAction(moveRight) { onMove(1); true }.takeIf { canMoveOn },
                        CustomAccessibilityAction(remove) { onRemove(); true },
                    )
                } else {
                    role = Role.Button
                }
            },
    ) {
        Box {
            IconTile(
                icon = shortcut.icon(),
                containerColor = tint.first,
                contentColor = tint.second,
                size = Dimensions.Component.shortcutTile,
                shape = MaterialTheme.shapes.large,
                modifier = if (nothingToSort && !editing) Modifier.alpha(Dimensions.Alpha.medium) else Modifier,
            )
            val corner = Modifier.align(Alignment.TopEnd).offset(x = Spacing.xs, y = -Spacing.xs)
            when {
                // The whole corner takes the tap; the badge in it is what shows.
                editing -> Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = Spacing.sm, y = -Spacing.sm)
                        .size(Dimensions.Icon.list)
                        .clip(CircleShape)
                        .clickable(onClick = onRemove),
                    contentAlignment = Alignment.Center,
                ) {
                    CornerMark(Icons.Rounded.Remove, MaterialTheme.colorScheme.inverseSurface, MaterialTheme.colorScheme.inverseOnSurface)
                }
                nothingToSort -> CornerMark(
                    Icons.Rounded.Check,
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    corner,
                )
                count != null -> Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = corner,
                ) {
                    Text(if (count > 99) "99+" else count.toString())
                }
            }
        }
    }
}

@Composable
private fun CornerMark(icon: ImageVector, fill: Color, ink: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(Dimensions.Icon.inline).background(fill, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(Dimensions.Icon.small))
    }
}

/** The next free place: faint, so it reads as room for one more and not as a fifth shortcut. */
@Composable
private fun AddTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.home_shortcut_add_title)
    ShortcutColumn(
        label = stringResource(R.string.home_shortcut_add),
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
            },
    ) {
        Box(
            modifier = Modifier
                .size(Dimensions.Component.shortcutTile)
                .border(Dimensions.Glass.rimWidth, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimensions.Icon.medium),
            )
        }
    }
}

@Composable
private fun ShortcutColumn(
    label: String,
    modifier: Modifier = Modifier,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    tile: @Composable () -> Unit,
) {
    Column(
        // Room above the tile for the badge on its corner, inside the clip.
        modifier = modifier.padding(top = Spacing.sm, bottom = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        tile()
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = iconLabelAutoSize(MaterialTheme.typography.labelLarge),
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

/** Its own soft colour, from the same tile pairs as Settings, so a shortcut is found by colour too. */
private fun HomeShortcut.tint(): Pair<Color, Color> = when (this) {
    HomeShortcut.UNSORTED -> orange_light to orange_dark
    HomeShortcut.SEARCH -> blue_light to blue_dark
    HomeShortcut.BILLS -> pink_light to pink_dark
    HomeShortcut.CALENDAR -> purple_light to purple_dark
    HomeShortcut.ACCOUNTS -> indigo_light to indigo_dark
    HomeShortcut.BUDGETS -> green_light to green_dark
    HomeShortcut.GOALS -> yellow_light to yellow_dark
    HomeShortcut.REVIEW -> cyan_light to cyan_dark
    HomeShortcut.RECURRING -> teal_light to teal_dark
    HomeShortcut.CHECKUP -> amber_light to amber_dark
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
