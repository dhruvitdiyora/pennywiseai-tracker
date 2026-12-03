package com.pennywiseai.tracker.presentation.plan

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.domain.challenges.ChallengeDay
import com.pennywiseai.tracker.domain.challenges.ChallengeKind
import com.pennywiseai.tracker.domain.challenges.ChallengeOutcome
import com.pennywiseai.tracker.domain.challenges.ChallengeProgress
import com.pennywiseai.tracker.domain.challenges.ChallengeRow
import com.pennywiseai.tracker.domain.challenges.ChallengeRun
import com.pennywiseai.tracker.domain.challenges.DayStatus
import com.pennywiseai.tracker.navigation.PlanSection
import com.pennywiseai.tracker.presentation.budgetgroups.BudgetGroupsScreen
import com.pennywiseai.tracker.presentation.budgetgroups.BudgetGroupsUiState
import com.pennywiseai.tracker.presentation.budgetgroups.BudgetGroupsViewModel
import com.pennywiseai.tracker.presentation.budgetgroups.MonthUnderBudget
import com.pennywiseai.tracker.presentation.budgetgroups.MonthUnderBudgetCard
import com.pennywiseai.tracker.presentation.budgetgroups.UnderBudgetCardState
import com.pennywiseai.tracker.presentation.goals.GoalsViewModel
import com.pennywiseai.tracker.domain.review.WeeklyGuessQuestion
import com.pennywiseai.tracker.presentation.home.WeeklyGuessCard
import com.pennywiseai.tracker.presentation.reimbursements.ReimbursementsContent
import com.pennywiseai.tracker.presentation.reimbursements.ReimbursementsUiState
import com.pennywiseai.tracker.presentation.settings.ConscienceScreenBody
import com.pennywiseai.tracker.presentation.settings.ConscienceUiState
import com.pennywiseai.tracker.presentation.settings.ConscienceStatus
import com.pennywiseai.tracker.presentation.settings.SettingsSearchBar
import com.pennywiseai.tracker.presentation.settings.SettingsSearchResults
import com.pennywiseai.tracker.presentation.subscriptions.SubscriptionsScreen
import com.pennywiseai.tracker.presentation.subscriptions.SubscriptionsUiState
import com.pennywiseai.tracker.presentation.subscriptions.SubscriptionsViewModel
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.utils.Money
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate

/** The screens stage 3 of the December 2026 upstream merge added, in both themes. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class PlanScreenVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test fun budgets_light() = shot(false) { Budgets() }

    @Test @Config(qualifiers = "+night") fun budgets_dark() = shot(true) { Budgets() }

    @Test fun bills_light() = shot(false) { Bills() }

    @Test @Config(qualifiers = "+night") fun bills_dark() = shot(true) { Bills() }

    @Test fun goals_light() = shot(false) { Goals() }

    @Test @Config(qualifiers = "+night") fun goals_dark() = shot(true) { Goals() }

    @Test fun challenges_start_light() = shot(false) { Challenges(start) }

    @Test @Config(qualifiers = "+night") fun challenges_start_dark() = shot(true) { Challenges(start) }

    @Test fun challenges_active_light() = shot(false) { Challenges(active) }

    @Test @Config(qualifiers = "+night") fun challenges_active_dark() = shot(true) { Challenges(active) }

    @Test fun challenges_result_light() = shot(false) { Challenges(result) }

    @Test @Config(qualifiers = "+night") fun challenges_result_dark() = shot(true) { Challenges(result) }

    @Test fun reimbursements_light() = shot(false) { ReimbursementsContent(reimbursements) }

    @Test @Config(qualifiers = "+night") fun reimbursements_dark() = shot(true) { ReimbursementsContent(reimbursements) }

    @Test fun reimbursements_empty_light() = shot(false) { ReimbursementsContent(ReimbursementsUiState(isLoading = false)) }

    @Test fun conscience_light() = shot(false) { Conscience() }

    @Test @Config(qualifiers = "+night") fun conscience_dark() = shot(true) { Conscience() }

    @Test fun settings_search_light() = shot(false) { Search() }

    @Test @Config(qualifiers = "+night") fun settings_search_dark() = shot(true) { Search() }

    @Test fun month_under_budget_light() = shot(false) { UnderBudget() }

    @Test @Config(qualifiers = "+night") fun month_under_budget_dark() = shot(true) { UnderBudget() }

    @Test fun weekly_guess_light() = shot(false) { Guess() }

    @Test @Config(qualifiers = "+night") fun weekly_guess_dark() = shot(true) { Guess() }

    private fun host(section: PlanSection) = PlanHost(section) {}

    @Composable
    private fun Budgets() {
        val viewModel = mockk<BudgetGroupsViewModel>(relaxed = true) {
            every { uiState } returns MutableStateFlow(
                BudgetGroupsUiState(isLoading = false, selectedYear = 2025, selectedMonth = 10)
            )
            every { underBudget } returns MutableStateFlow(UnderBudgetCardState(ready = true))
            every { celebrate } returns MutableStateFlow(false)
        }
        BudgetGroupsScreen(viewModel = viewModel, planHost = host(PlanSection.BUDGETS))
    }

    @Composable
    private fun Bills() {
        val viewModel = mockk<SubscriptionsViewModel>(relaxed = true) {
            every { uiState } returns MutableStateFlow(SubscriptionsUiState(isLoading = false))
            every { accounts } returns MutableStateFlow(emptyList())
            every { loanEvents } returns MutableStateFlow(emptyMap())
        }
        SubscriptionsScreen(viewModel = viewModel, planHost = host(PlanSection.BILLS))
    }

    @Composable
    private fun Goals() {
        val viewModel = mockk<GoalsViewModel>(relaxed = true) {
            every { activeGoals } returns MutableStateFlow(emptyList())
            every { archivedGoals } returns MutableStateFlow(emptyList())
        }
        PlanGoalsScreen(host(PlanSection.GOALS), onNavigateBack = {}, onOpenGoal = {}, onCreateGoal = {}, viewModel = viewModel)
    }

    @Composable
    private fun Challenges(state: ChallengesUiState) = PlanChallengesContent(host(PlanSection.CHALLENGES), state)

    @Composable
    private fun Conscience() = ConscienceScreenBody(
        state = ConscienceUiState(
            enabled = true,
            status = ConscienceStatus.LISTENING,
            example = "Third coffee today. The beans send their thanks.",
        ),
    )

    @Composable
    private fun Search() {
        androidx.compose.foundation.layout.Column {
            SettingsSearchBar(TextFieldState("backup"), focus = false, onFocusChange = {}, focusRequester = FocusRequester(), onClose = {})
            SettingsSearchResults("backup", PaddingValues(16.dp), onNavigate = {})
        }
    }

    @Composable
    private fun UnderBudget() = androidx.compose.foundation.layout.Column {
        MonthUnderBudgetCard(
            MonthUnderBudget(LocalDate.of(2025, 10, 1), LocalDate.of(2025, 10, 31), "INR"), onDismiss = {},
        )
    }

    @Composable
    private fun Guess() = androidx.compose.foundation.layout.Column { WeeklyGuessCard(
        WeeklyGuessQuestion(
            weekStart = monday, weekEnd = monday.plusDays(6), category = "Food & Dining", currency = "INR",
            actual = BigDecimal("1800"), max = BigDecimal("4000"), step = BigDecimal("50"), chips = emptyList(),
        ),
        onOpen = {}, onDismiss = {}, onStop = {},
    ) }

    private val monday: LocalDate = LocalDate.of(2025, 11, 17)
    private val run = ChallengeRun(id = "r", kind = ChallengeKind.NO_SPEND_DAYS, startEpochDay = monday.toEpochDay())

    private val start = ChallengesUiState(categories = listOf("Food & Dining", "Shopping", "Entertainment"))
    private val active = ChallengesUiState(
        active = ChallengeProgress(
            run = run,
            days = listOf(
                DayStatus.CLEAN, DayStatus.MISSED, DayStatus.CLEAN, DayStatus.PENDING,
                DayStatus.FUTURE, DayStatus.FUTURE, DayStatus.FUTURE,
            ).mapIndexed { i, status ->
                ChallengeDay(
                    monday.plusDays(i.toLong()),
                    status,
                    if (status == DayStatus.MISSED) listOf(ChallengeRow(1, monday, setOf("Shopping"), "Corner Shop")) else emptyList(),
                )
            },
            on = monday.plusDays(3),
        ),
    )
    private val result = start.copy(result = ChallengeOutcome(run, cleanDays = 3, won = true))

    private val reimbursements = ReimbursementsUiState(
        isLoading = false,
        pending = listOf(txn(1, "Taxi", "850", ReimbursementStatus.PENDING), txn(2, "Team lunch", "2400", ReimbursementStatus.PENDING)),
        reimbursed = listOf(txn(3, "Hotel", "6100", ReimbursementStatus.REIMBURSED)),
        pendingTotals = mapOf("INR" to Money(BigDecimal("3250"), "INR")),
    )

    private fun txn(id: Long, merchant: String, amount: String, status: ReimbursementStatus) = TransactionEntity(
        id = id,
        amount = BigDecimal(amount),
        merchantName = merchant,
        category = "Travel",
        transactionType = TransactionType.EXPENSE,
        dateTime = monday.atTime(10, 0),
        transactionHash = "h$id",
        reimbursementStatus = status,
    )

    private fun shot(dark: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage()
    }
}
