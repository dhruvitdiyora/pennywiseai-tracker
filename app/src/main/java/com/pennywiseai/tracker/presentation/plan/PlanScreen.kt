package com.pennywiseai.tracker.presentation.plan

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.navigation.PlanSection
import com.pennywiseai.tracker.presentation.goals.GoalsSection
import com.pennywiseai.tracker.presentation.goals.GoalsViewModel
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.PennyWiseSegmentedSwitcher
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/**
 * Set when a screen draws as one section of Plan: titled "Plan", with the
 * Budgets · Bills · Goals · Challenges switch heading its list.
 */
@Immutable
class PlanHost(val section: PlanSection, val onSelect: (PlanSection) -> Unit)

@StringRes
private fun PlanSection.labelRes(): Int = when (this) {
    PlanSection.BUDGETS -> R.string.budgets_title
    PlanSection.BILLS -> R.string.plan_bills
    PlanSection.GOALS -> R.string.goals_section_title
    PlanSection.CHALLENGES -> R.string.challenges_title
}

/** The switch between Plan's sections, scrolling with the list like the Loans filter. */
@Composable
fun PlanSwitcher(host: PlanHost, modifier: Modifier = Modifier) {
    PennyWiseSegmentedSwitcher(
        options = PlanSection.entries.map { stringResource(it.labelRes()) },
        selectedIndex = host.section.ordinal,
        onIndexChange = { host.onSelect(PlanSection.entries[it]) },
        modifier = modifier.fillMaxWidth(),
    )
}

/** Plan's Goals section: the switch, then the goals. */
@Composable
fun PlanGoalsScreen(
    host: PlanHost,
    onNavigateBack: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    onCreateGoal: () -> Unit,
    viewModel: GoalsViewModel = hiltViewModel(),
) {
    PlanListScreen(host, onNavigateBack) {
        item(key = "goals") { GoalsSection(onOpenGoal = onOpenGoal, onCreateGoal = onCreateGoal, showTitle = false, viewModel = viewModel) }
    }
}

/** A Plan section drawn as one list under the Plan title and switch. */
@Composable
internal fun PlanListScreen(
    host: PlanHost,
    onNavigateBack: () -> Unit,
    // Challenges show no amounts, so they offer no "reveal".
    revealAmountsAction: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val hazeState = remember { HazeState() }
    val listState = rememberLazyListState()
    PennyWiseScaffold(
        title = stringResource(R.string.nav_plan),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.budgets_back),
        hazeState = hazeState,
        revealAmountsAction = revealAmountsAction,
        actions = actions,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.content,
                end = Dimensions.Padding.content,
                top = Dimensions.Padding.content + padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + Dimensions.Component.fabScrollClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            flingBehavior = rememberOverscrollFlingBehavior { listState },
        ) {
            item(key = "plan_switch") { PlanSwitcher(host) }
            content()
        }
    }
}
