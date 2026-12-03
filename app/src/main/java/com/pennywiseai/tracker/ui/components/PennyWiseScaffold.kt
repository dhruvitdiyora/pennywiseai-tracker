package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.pennywiseai.tracker.ui.theme.Dimensions
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/**
 * The app's screen scaffold.
 *
 * With a [title] it draws the standard top bar: Cashiro's large, collapsing
 * [CustomTitleTopAppBar] (big emphasised title that shrinks into a centred compact
 * bar as the content scrolls, frosted over the content) with a tonal back button.
 * Pass [onNavigateBack] + [backContentDescription] for that button; a legacy
 * [navigationIcon] still works and is set on the same tonal disc. [actions] lay out
 * in a row in both bar states.
 *
 * - [largeTitle] = false keeps the old single-row Material bar (dense tools,
 *   full-screen editors, anything whose content must not move under the bar).
 * - [hazeState]: pass yours if the screen already marks its own `hazeSource`;
 *   otherwise the scaffold marks the content slot itself.
 * - [customTopBar] replaces the bar entirely (`{}` for none).
 *
 * The large bar collapses from the content's nested scroll, which the scaffold
 * wires up itself — the content only needs to scroll (LazyColumn, verticalScroll).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PennyWiseScaffold(
    modifier: Modifier = Modifier,
    title: String = "",
    subtitle: String? = null,
    onNavigateBack: (() -> Unit)? = null,
    backContentDescription: String? = null,
    navigationIcon: @Composable (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    largeTitle: Boolean = true,
    hazeState: HazeState? = null,
    transparentTopBar: Boolean = false,
    customTopBar: @Composable (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    floatingActionButtonPosition: FabPosition = FabPosition.End,
    containerColor: Color = MaterialTheme.colorScheme.background,
    contentColor: Color = contentColorFor(containerColor),
    /** [RevealAmountsAction] first in the bar's actions, while amounts are hidden. */
    revealAmountsAction: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    val navigation: (@Composable () -> Unit)? = when {
        onNavigateBack != null -> {
            {
                TonalNavigationButton(
                    onClick = onNavigateBack,
                    contentDescription = backContentDescription.orEmpty(),
                )
            }
        }
        navigationIcon != null -> {
            { TonalNavigationDisc(navigationIcon) }
        }
        else -> null
    }

    if (customTopBar == null && largeTitle && title.isNotEmpty()) {
        val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
        val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val ownHaze = remember { HazeState() }
        val haze = hazeState ?: ownHaze
        Scaffold(
            modifier = modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
            topBar = {
                CustomTitleTopAppBar(
                    scrollBehaviorSmall = scrollBehaviorSmall,
                    scrollBehaviorLarge = scrollBehaviorLarge,
                    title = title,
                    subtitle = subtitle,
                    hasBackButton = navigation != null,
                    navigationContent = navigation ?: {},
                    actionContent = {
                        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
                    },
                    hazeState = haze,
                    revealAmountsAction = revealAmountsAction,
                )
            },
            bottomBar = bottomBar,
            snackbarHost = snackbarHost,
            floatingActionButton = floatingActionButton,
            floatingActionButtonPosition = floatingActionButtonPosition,
            containerColor = containerColor,
            contentColor = contentColor,
        ) { padding ->
            if (hazeState != null) {
                content(padding)
            } else {
                Box(modifier = Modifier.fillMaxSize().hazeSource(ownHaze)) { content(padding) }
            }
        }
        return
    }

    Scaffold(
        modifier = modifier,
        topBar = customTopBar ?: {
            TopAppBar(
                title = { if (title.isNotEmpty()) Text(title) },
                navigationIcon = navigation ?: {},
                actions = {
                    if (revealAmountsAction) RevealAmountsAction()
                    actions()
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (transparentTopBar) Color.Transparent else MaterialTheme.colorScheme.surface,
                ),
            )
        },
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        floatingActionButtonPosition = floatingActionButtonPosition,
        containerColor = containerColor,
        contentColor = contentColor,
        content = content,
    )
}

/**
 * Sets a caller's own navigation button on the same tonal `surfaceContainer` disc as
 * [TonalNavigationButton], so legacy `navigationIcon = { IconButton(...) }` call
 * sites match the standard back button until they move to `onNavigateBack`.
 */
@Composable
private fun TonalNavigationDisc(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .padding(start = Dimensions.Padding.content)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
