package com.pennywiseai.tracker.ui.components

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.pennywiseai.tracker.ui.animations.pwFadeIn
import com.pennywiseai.tracker.ui.animations.pwFadeOut
import com.pennywiseai.tracker.ui.effects.BlurredAnimatedVisibility
import com.pennywiseai.tracker.ui.effects.LocalBlurEffects
import com.pennywiseai.tracker.ui.effects.frostedBlur
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AmountPrivacy
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun CustomTitleTopAppBar(
    modifier: Modifier = Modifier,
    scrollBehaviorSmall: TopAppBarScrollBehavior,
    scrollBehaviorLarge: TopAppBarScrollBehavior,
    title: String,
    subtitle: String? = null,
    isHomeScreen: Boolean = false,
    hasBackButton: Boolean = false,
    actionContent: @Composable () -> Unit = {},
    navigationContent: @Composable () -> Unit = {},
    extraInfoCard: @Composable () -> Unit = {},
    userName: String = "",
    profileImageUri: String? = null,
    profileBackgroundColor: Int = 0,
    hazeState: HazeState = HazeState(),
    blurEffects: Boolean = LocalBlurEffects.current,
    /**
     * Dissolve the content scrolling under the collapsed bar (#101). Off for a screen
     * whose content starts with a fixed header (Transactions' search field, Add's
     * switcher): the scrim would fade that header, so the screen fades its own list.
     */
    contentScrim: Boolean = true,
    /** [RevealAmountsAction] first in the actions. Home has its own eye. */
    revealAmountsAction: Boolean = !isHomeScreen,
) {
    val collapsedFraction = scrollBehaviorLarge.state.collapsedFraction
    val actions: @Composable () -> Unit = {
        if (revealAmountsAction && AmountPrivacy.hidden) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RevealAmountsAction()
                // With no action of its own, the eye still ends on the screen gutter.
                Row(
                    modifier = Modifier.widthIn(min = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) { actionContent() }
            }
        } else {
            actionContent()
        }
    }

    // LargeTopAppBar — only when we have a separate large behavior
    if (scrollBehaviorLarge != scrollBehaviorSmall) {
        LargerTopAppBar(
            scrollBehaviorLarge = scrollBehaviorLarge,
            title = title,
            subtitle = subtitle,
            isHomeScreen = isHomeScreen,
            hasBackButton = hasBackButton,
            collapsedFraction = collapsedFraction,
            actionContent = actions,
            navigationContent = navigationContent,
            extraInfoCard = extraInfoCard,
            hazeState = hazeState,
            blurEffects = blurEffects,
            themeColors = MaterialTheme.colorScheme
        )
    }

    // Regular TopAppBar — fades in as LargeTopAppBar collapses
    RegularTopAppBar(
        scrollBehaviorSmall = scrollBehaviorSmall,
        title = title,
        subtitle = subtitle,
        isHomeScreen = isHomeScreen,
        hasBackButton = hasBackButton,
        actionContent = actions,
        navigationContent = navigationContent,
        userName = userName,
        profileImageUri = profileImageUri,
        profileBackgroundColor = profileBackgroundColor,
        collapsedFraction = if (scrollBehaviorLarge != scrollBehaviorSmall) collapsedFraction else 1f,
        modifier = modifier,
        hazeState = hazeState,
        blurEffects = blurEffects,
        // A single pinned bar (no large one) has no collapsed state to follow; its
        // screens keep their own content clear of it.
        scrimAlpha = {
            if (contentScrim && scrollBehaviorLarge != scrollBehaviorSmall) {
                scrollBehaviorLarge.state.collapsedFraction
            } else {
                0f
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LargerTopAppBar(
    modifier: Modifier = Modifier,
    scrollBehaviorLarge: TopAppBarScrollBehavior,
    title: String,
    subtitle: String?,
    isHomeScreen: Boolean,
    hasBackButton: Boolean = false,
    collapsedFraction: Float,
    extraInfoCard: @Composable () -> Unit = {},
    actionContent: @Composable () -> Unit = {},
    navigationContent: @Composable () -> Unit = {},
    hazeState: HazeState,
    blurEffects: Boolean = true,
    themeColors: ColorScheme,
) {
    // The M3 Expressive flexible bar. Without a subtitle it lays out exactly
    // like the LargeTopAppBar it replaced (same internals and title padding);
    // our title sets its own emphasized style, so the bar's default type
    // doesn't apply.
    LargeFlexibleTopAppBar(
        title = {
            TitleForLargeTopAppBar(
                title = title,
                isHomeScreen = isHomeScreen,
                modifier = modifier,
                extraInfoCard = extraInfoCard,
            )
        },
        subtitle = subtitle?.let {
            {
                Text(
                    text = it,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // Lines up with the title's start inset.
                    modifier = Modifier.padding(start = Spacing.smd)
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent
        ),
        navigationIcon = {
            BlurredAnimatedVisibility(
                visible = hasBackButton && !isHomeScreen,
                enter = pwFadeIn(),
                exit = pwFadeOut()
            ) {
                navigationContent()
            }
        },
        actions = {
            BlurredAnimatedVisibility(
                visible = !isHomeScreen,
                enter = pwFadeIn(),
                exit = pwFadeOut()
            ) {
                // Lay multiple actions (e.g. Edit + overflow) out horizontally. The
                // visibility wrapper renders into a Box, not a RowScope, so without
                // this Row the icons stack on top of each other in the expanded bar.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    actionContent()
                }
            }
        },
        collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
        expandedHeight = when {
            isHomeScreen -> Dimensions.Component.homeAppBarExpandedHeight
            subtitle != null -> Dimensions.Component.appBarExpandedHeightWithSubtitle
            else -> Dimensions.Component.appBarExpandedHeight
        },
        windowInsets = WindowInsets(0.dp),
        scrollBehavior = scrollBehaviorLarge,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (blurEffects) Modifier.frostedBlur(
                    hazeState,
                    blurRadius = 10.dp,
                    edgeTreatment = BlurredEdgeTreatment.Rectangle,
                    progressive = HazeProgressive.verticalGradient(startIntensity = 1f, endIntensity = 0f),
                ) else Modifier
            )
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        themeColors.background,
                        Color.Transparent
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            // Gone by half-collapse so the large title never lingers over the
            // first row while the compact bar fades in.
            .alpha(CollapsingTitleFade.expanded(collapsedFraction))
    )
}

@Composable
private fun TitleForLargeTopAppBar(
    modifier: Modifier = Modifier,
    title: String,
    isHomeScreen: Boolean,
    extraInfoCard: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        BlurredAnimatedVisibility(
            visible = !isHomeScreen,
            enter = pwFadeIn(),
            exit = pwFadeOut()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMediumEmphasized,
                textAlign = TextAlign.Start,
                modifier = modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.smd)
            )
        }
        extraInfoCard()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegularTopAppBar(
    modifier: Modifier = Modifier,
    scrollBehaviorSmall: TopAppBarScrollBehavior,
    title: String,
    subtitle: String?,
    isHomeScreen: Boolean,
    hasBackButton: Boolean = false,
    actionContent: @Composable () -> Unit = {},
    navigationContent: @Composable () -> Unit = {},
    userName: String = "",
    profileImageUri: String? = null,
    profileBackgroundColor: Int = 0,
    collapsedFraction: Float,
    hazeState: HazeState,
    blurEffects: Boolean = true,
    scrimAlpha: () -> Float = { 0f },
) {
    // The scrim is drawn here, outside the animated (blurred) layer below: inside it,
    // the device renders the layer offscreen at the bar's own size and clips anything
    // drawn past its bottom edge (#101).
    val pageBackground = MaterialTheme.colorScheme.background
    Box(modifier = Modifier.scrimBelow(pageBackground, scrimAlpha)) {
        BlurredAnimatedVisibility(
            visible = collapsedFraction > 0.01f,
            enter = pwFadeIn(),
            exit = pwFadeOut()
        ) {
            val barColors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            )
            val navigationIcon: @Composable () -> Unit = {
                BlurredAnimatedVisibility(
                    visible = hasBackButton,
                    enter = pwFadeIn(),
                    exit = pwFadeOut()
                ) {
                    navigationContent()
                }
            }
            val barModifier = modifier
                .fillMaxWidth()
                .compactBarGlass(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars)
                .alpha(collapsedFraction)

            if (isHomeScreen) {
                // Home's "title" is an avatar next to a name — it belongs at the
                // start, so this one stays a plain (start-aligned) app bar.
                TopAppBar(
                    title = {
                        HomeBarTitle(
                            userName = userName,
                            profileImageUri = profileImageUri,
                            profileBackgroundColor = profileBackgroundColor,
                        )
                    },
                    colors = barColors,
                    navigationIcon = navigationIcon,
                    actions = { actionContent() },
                    scrollBehavior = scrollBehaviorSmall,
                    windowInsets = WindowInsets(0.dp),
                    modifier = barModifier
                )
            } else {
                // CenterAlignedTopAppBar centres against the *bar*, not against
                // whatever is left over beside the navigation icon. This used to
                // be a hand-rolled -26dp nudge applied only when the caller
                // claimed to have no action button — so the nine screens that
                // claimed an action button while rendering none ended up with the
                // title visibly off to the right.
                // One line with a gap either side. A long title between two actions
                // ("Transaction Details" beside Edit and ⋯) first shrinks a step or two
                // to fit, and only ellipsizes past that.
                // Shows only once the large title has faded out, so the two never overlap.
                val titleModifier = Modifier.graphicsLayer { alpha = CollapsingTitleFade.collapsed(collapsedFraction) }
                val barTitle: @Composable () -> Unit = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = MaterialTheme.typography.titleSmall.fontSize,
                            maxFontSize = MaterialTheme.typography.titleLarge.fontSize,
                        ),
                        modifier = titleModifier.padding(horizontal = Spacing.sm),
                    )
                }
                if (subtitle == null) {
                    CenterAlignedTopAppBar(
                        title = barTitle,
                        colors = barColors,
                        navigationIcon = navigationIcon,
                        actions = { actionContent() },
                        scrollBehavior = scrollBehaviorSmall,
                        windowInsets = WindowInsets(0.dp),
                        modifier = barModifier
                    )
                } else {
                    // Same centred layout (both share M3's single-row bar), plus
                    // the subtitle line under the title.
                    TopAppBar(
                        title = barTitle,
                        subtitle = {
                            Text(text = subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = titleModifier)
                        },
                        titleHorizontalAlignment = Alignment.CenterHorizontally,
                        colors = barColors,
                        navigationIcon = navigationIcon,
                        actions = { actionContent() },
                        scrollBehavior = scrollBehaviorSmall,
                        windowInsets = WindowInsets(0.dp),
                        modifier = barModifier
                    )
                }
            }
        }
    }
}

/**
 * How the large and the collapsed title hand over while the bar collapses. The two bars are
 * stacked: the large one is gone by [HANDOFF] and the compact one's title starts there, a
 * fade-through, so at most one title is ever visible. The compact bar's chrome (back arrow,
 * actions) keeps its own fade.
 */
internal object CollapsingTitleFade {
    const val HANDOFF = 0.5f

    /** Alpha for the large bar at [collapsedFraction]: 1 when expanded, 0 from [HANDOFF]. */
    fun expanded(collapsedFraction: Float): Float = (1f - collapsedFraction / HANDOFF).coerceIn(0f, 1f)

    /** Extra alpha for the collapsed bar's title: 0 up to [HANDOFF], 1 when collapsed. */
    fun collapsed(collapsedFraction: Float): Float = ((collapsedFraction - HANDOFF) / (1f - HANDOFF)).coerceIn(0f, 1f)
}

/** Home's start-aligned title: avatar plus the user's name. */
@Composable
private fun HomeBarTitle(
    userName: String,
    profileImageUri: String?,
    profileBackgroundColor: Int,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = Spacing.xs)
    ) {
        Box(
            modifier = Modifier
                .size(Dimensions.Icon.large)
                .clip(CircleShape)
                .background(
                    if (profileBackgroundColor != 0) Color(profileBackgroundColor)
                    else MaterialTheme.colorScheme.primaryContainer
                ),
            contentAlignment = Alignment.Center
        ) {
            val avatarResId = profileImageUri?.let { AvatarHelper.resolveAvatarDrawable(it) }
            if (avatarResId != null) {
                Image(
                    painter = painterResource(id = avatarResId),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else if (profileImageUri != null) {
                AsyncImage(
                    model = profileImageUri,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                val initials = remember(userName) {
                    val parts = userName.trim().split("\\s+".toRegex())
                    if (parts.size >= 2) {
                        "${parts.first().first()}${parts.last().first()}".uppercase()
                    } else {
                        userName.trim().take(2).uppercase()
                    }
                }
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.width(Spacing.smd))
        Text(
            text = userName.ifBlank { "Kharcha Paani" },
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Start,
        )
    }
}

/**
 * Surface for the collapsed (sticky) top bar: the solid page colour. What scrolls
 * beneath it dissolves under the bar's scrim ([scrimBelow]), drawn by the bar's
 * outermost node: a fade drawn here, inside the bar's animated layer, was clipped
 * at the bar's edge on a device and never showed (#101).
 *
 * It used to be frosted glass (a Haze blur under an 88-97% tint), but at that
 * density the blur added nothing except a legible ghost of whatever passed under
 * the bar, so it is a plain surface whether or not blur is on.
 */
fun Modifier.compactBarGlass(pageBackground: Color): Modifier = this.background(pageBackground)
