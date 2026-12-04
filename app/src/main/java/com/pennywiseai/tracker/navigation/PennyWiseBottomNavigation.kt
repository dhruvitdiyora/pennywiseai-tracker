package com.pennywiseai.tracker.navigation

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.preferences.NavBarStyle
import com.pennywiseai.tracker.ui.animations.rememberAnimationsEnabled
import com.pennywiseai.tracker.ui.components.DockedActionButton
import com.pennywiseai.tracker.ui.components.NavDockAction
import com.pennywiseai.tracker.ui.components.NavDockState
import com.pennywiseai.tracker.ui.components.mascot.Mascot
import com.pennywiseai.tracker.ui.components.mascot.MascotMood
import com.pennywiseai.tracker.ui.components.mascot.MascotReaction
import com.pennywiseai.tracker.ui.components.mascot.MascotShape
import com.pennywiseai.tracker.ui.effects.BlurredAnimatedVisibility
import com.pennywiseai.tracker.ui.effects.frostedBlur
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import dev.chrisbanes.haze.HazeState
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun PennyWiseBottomNavigation(
    modifier: Modifier = Modifier,
    /** Route of the tab on screen ([BottomNavItem.route]), or null. */
    selectedRoute: String?,
    onTabSelected: (BottomNavItem) -> Unit,
    navBarStyle: NavBarStyle,
    hideLabels: Boolean = false,
    hidePill: Boolean = false,
    blurEffects: Boolean = true,
    visible: Boolean = true,
    hiddenTabs: Set<String> = emptySet(),
    /** What the Chat tab's owl has turned into for a moment, or null for the owl. */
    chatReaction: MascotReaction? = null,
    hazeState: HazeState = remember { HazeState() },
) {
    val navigationItems = BottomNavItem.visible(hiddenTabs)
    val containerColor = MaterialTheme.colorScheme.surface
    val view = LocalView.current

    // A leaving bar still draws (and hit-tests) through its exit. Ignore its taps,
    // or a tab tap would strand a push and the docked Sync would scan behind it.
    fun navigateTo(item: BottomNavItem) {
        if (!visible) return
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        onTabSelected(item)
    }
    // The bar comes back from under a pushed screen (Add) already holding the save's
    // reaction. The owl shows a beat first, then turns, so the change is seen, not missed.
    val animate = rememberAnimationsEnabled()
    // Set while the bar is away, so its first frame back is already the owl.
    var arriving by remember { mutableStateOf(animate) }
    LaunchedEffect(visible, animate) {
        arriving = animate
        if (!visible) return@LaunchedEffect
        if (animate) delay(CHAT_TAB_ENTRANCE_MS)
        arriving = false
    }
    val shownReaction = if (arriving) null else chatReaction

    // TalkBack skips a leaving bar too, rather than announce tabs that do nothing.
    Box(modifier = if (visible) modifier else modifier.clearAndSetSemantics {}) {
        // NORMAL style NavigationBar
        BlurredAnimatedVisibility(
            visible = visible && navBarStyle == NavBarStyle.NORMAL,
            enter = navBarEnter(),
            exit = navBarExit(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                HorizontalDivider(
                    thickness = Dimensions.Component.dividerThickness,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface.copy(
                        alpha = if (blurEffects) 0.5f else 1f
                    ),
                    tonalElevation = Dimensions.Elevation.raisedCard,
                    modifier = Modifier.then(
                        if (blurEffects) Modifier.frostedBlur(hazeState, tint = containerColor, blurRadius = 20.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded) else Modifier
                    )
                ) {
                    navigationItems.forEach { item ->
                        val title = stringResource(item.titleRes)
                        val selected = item.route == selectedRoute
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navigateTo(item)
                            },
                            icon = {
                                // Without a pill or a label there is nothing
                                // else marking the selected item, so the glyph
                                // steps up to carry that weight.
                                val iconSize = if (hidePill && hideLabels) Dimensions.Icon.large
                                else Dimensions.Icon.medium
                                val selectedTint = if (hidePill) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onPrimaryContainer
                                if (item == BottomNavItem.Chat) {
                                    ChatTabMascot(
                                        label = title,
                                        selected = selected,
                                        selectedTint = selectedTint,
                                        mutedWhenUnselected = hidePill && hideLabels,
                                        size = iconSize,
                                        reaction = shownReaction
                                    )
                                } else {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = title,
                                        tint = if (selected) selectedTint else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(iconSize)
                                    )
                                }
                            },
                            label = if (hideLabels) null else {
                                {
                                    Text(
                                        text = title,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = if (hidePill) Color.Transparent
                                else MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        }

        // FLOATING style HorizontalFloatingToolbar
        BlurredAnimatedVisibility(
            visible = visible && navBarStyle == NavBarStyle.FLOATING,
            enter = navBarEnter(),
            exit = navBarExit(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                HorizontalFloatingToolbar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .clip(FloatingToolbarDefaults.ContainerShape)
                        .then(
                            // Tinted with the bar's own surface: untinted, the blur of a
                            // bright avatar scrolling under the bar spread into a coloured
                            // glow around the tabs (#107).
                            if (blurEffects) {
                                Modifier.frostedBlur(
                                    hazeState,
                                    tint = MaterialTheme.colorScheme.surfaceContainerLow,
                                    blurRadius = 20.dp,
                                    edgeTreatment = BlurredEdgeTreatment.Unbounded,
                                )
                            } else {
                                Modifier
                            }
                        )
                        .zIndex(1000f)
                        .animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()),
                    colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
                        toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(
                            alpha = if (blurEffects) FLOATING_BAR_GLASS_ALPHA else 1f
                        ),
                    ),
                    expanded = true,
                ) {
                    // The checked tile is translucent over the toolbar glass, so the stock
                    // on-colour (white on a mid-grey tertiary in the branded light scheme)
                    // can fail contrast. Pick whichever of the theme's on-colour and
                    // onSurface reads best against the *composited* tile.
                    val scheme = MaterialTheme.colorScheme
                    val checkedFill = if (blurEffects) scheme.tertiaryContainer.copy(0.6f)
                    else scheme.tertiaryContainer
                    val toolbarFill = scheme.surfaceContainerLow.copy(alpha = if (blurEffects) FLOATING_BAR_GLASS_ALPHA else 1f)
                    val checkedBackdrop = checkedFill
                        .compositeOver(toolbarFill.compositeOver(scheme.background))
                    val checkedContent = listOf(
                        scheme.onTertiaryContainer,
                        scheme.onSurface,
                        Color.Black,
                        Color.White,
                    ).maxBy {
                        ColorUtils.calculateContrast(it.toArgb(), checkedBackdrop.toArgb())
                    }
                    navigationItems.forEach { item ->
                        val title = stringResource(item.titleRes)
                        val selected = item.route == selectedRoute

                        FilledTonalToggleButton(
                            checked = selected,
                            onCheckedChange = {
                                navigateTo(item)
                            },
                            // Cashiro: pill at rest, a softer rounded rect when checked.
                            shapes = ToggleButtonShapes(
                                shape = FloatingToolbarDefaults.ContainerShape,
                                pressedShape = MaterialTheme.shapes.extraLarge,
                                checkedShape = MaterialTheme.shapes.extraLarge
                            ),
                            colors = ToggleButtonDefaults.colors(
                                containerColor = if (blurEffects)
                                    MaterialTheme.colorScheme.surfaceBright.copy(0.6f)
                                else MaterialTheme.colorScheme.surfaceBright,
                                contentColor = MaterialTheme.colorScheme.inverseSurface,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceBright.copy(0.7f),
                                disabledContentColor = MaterialTheme.colorScheme.inverseSurface.copy(0.5f),
                                checkedContainerColor = if (blurEffects)
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(0.6f)
                                else MaterialTheme.colorScheme.tertiaryContainer,
                                checkedContentColor = checkedContent,
                            ),
                            modifier = Modifier.padding(horizontal = Spacing.xs)
                        ) {
                            if (item == BottomNavItem.Chat) {
                                ChatTabMascot(
                                    label = title,
                                    selected = selected,
                                    selectedTint = checkedContent,
                                    mutedWhenUnselected = false,
                                    size = Dimensions.Icon.medium,
                                    reaction = shownReaction
                                )
                            } else {
                                Icon(imageVector = item.icon, contentDescription = title)
                            }
                            AnimatedVisibility(
                                visible = selected,
                                enter = fadeIn() + expandHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()),
                                exit = fadeOut() + shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec())
                            ) {
                                Text(
                                    text = title,
                                    modifier = Modifier.padding(start = Spacing.sm)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * How much of a tab's icon, centred at [iconCenter], the indicator centred at
 * [indicatorCenter] covers: 1 under it, 0 clear of it, linear while an edge crosses the icon.
 */
private fun indicatorCoverage(indicatorCenter: Dp, iconCenter: Dp, indicatorWidth: Dp): Float {
    val icon = Dimensions.Icon.medium
    val distance = (indicatorCenter - iconCenter).value.absoluteValue
    return (((indicatorWidth + icon) / 2).value - distance).div(icon.value).coerceIn(0f, 1f)
}

/**
 * The Chat tab's owl, or the shape of a [reaction] for a moment. Unselected it takes the
 * accent so the assistant stands out — unless [mutedWhenUnselected] (no pill and no label),
 * when colour is the only cue left and it mutes like its neighbours. Selected it takes
 * [selectedTint] like the other tabs, so it reads on the pill. It is decoration: the slot
 * keeps the tab's name and the click goes to the tab.
 */
@Composable
private fun ChatTabMascot(
    label: String,
    selected: Boolean,
    selectedTint: Color,
    mutedWhenUnselected: Boolean,
    size: Dp,
    reaction: MascotReaction?,
) {
    Box(modifier = Modifier.semantics { contentDescription = label }) {
        Mascot(
            size = size,
            shape = reaction?.shape ?: MascotShape.Owl,
            mood = reaction?.mood ?: MascotMood.Calm,
            tint = when {
                selected -> selectedTint
                mutedWhenUnselected -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.primary
            }
        )
    }
}

// Nav show/hide is chrome: a quick fade with a short slide (a quarter of the bar), not a
// full-height bouncy move.
@Composable
private fun navBarEnter(): EnterTransition {
    val motion = MaterialTheme.motionScheme
    return fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.fastSpatialSpec()) { it / 4 }
}

@Composable
private fun navBarExit(): ExitTransition {
    val motion = MaterialTheme.motionScheme
    return fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { it / 4 }
}

/** How long the owl shows as the bar comes back before it turns into a held reaction: past the bar's own entrance. */
private const val CHAT_TAB_ENTRANCE_MS = 350L

/**
 * Fill of the floating bar over its blur. Dense enough that a saturated avatar or
 * logo passing under the bar reads as a faint tint, not a coloured glow (#107).
 */
private const val FLOATING_BAR_GLASS_ALPHA = 0.88f
